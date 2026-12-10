/*
 * Copyright 2011-2026 GatlingCorp (https://gatling.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.gatling.http.engine.tx

import io.gatling.core.CoreComponents
import io.gatling.core.controller.throttle.Throttler
import io.gatling.core.util.NameGen
import io.gatling.http.cache.{ HttpCaches, SslContextSupport }
import io.gatling.http.client.HttpListener
import io.gatling.http.client.util.Pair
import io.gatling.http.cors.{ Cors, Credentials }
import io.gatling.http.engine.{ GatlingHttpListener, HttpEngine }
import io.gatling.http.engine.response._
import io.gatling.http.fetch.ResourceFetcher
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.referer.RefererHandling
import io.gatling.http.response.HttpFailure

import com.typesafe.scalalogging.StrictLogging

final class HttpTxExecutor(
    coreComponents: CoreComponents,
    httpEngine: HttpEngine,
    httpCaches: HttpCaches,
    defaultStatsProcessor: DefaultStatsProcessor,
    httpProtocol: HttpProtocol
) extends NameGen
    with StrictLogging {
  import coreComponents._

  private[http] val resourceFetcher = new ResourceFetcher(coreComponents, httpCaches, httpProtocol, httpTxExecutor = this)

  // performed when sending, after applying permanent redirects, so the validators are the ones of the actual target
  private def withCacheValidators(tx: HttpTx): HttpTx =
    httpCaches.withValidators(tx.session, tx.request.clientRequest) match {
      case Some(clientRequest) => tx.copy(request = tx.request.copy(clientRequest = clientRequest), cacheValidators = true)
      case _                   => tx
    }

  // like Chrome, a page reused from the cache is still the referrer of the next requests
  private def withCachedPageReferer(tx: HttpTx): HttpTx =
    if (tx.resourceTx.isEmpty) {
      val clientRequest = tx.request.clientRequest
      val document = httpCaches.contentCacheEntry(tx.session, clientRequest).flatMap(_.document)
      tx.copy(session = RefererHandling.storeReferer(clientRequest, document, tx.request.requestConfig.httpProtocol)(tx.session))
    } else {
      tx
    }

  private def executeWithCache(origTx: HttpTx)(f: HttpTx => Unit): Unit = {
    val redirectedTx = httpCaches.applyPermanentRedirect(origTx)
    val clientRequest = redirectedTx.request.clientRequest
    val uri = clientRequest.getUri

    if (!httpCaches.isFresh(redirectedTx.session, clientRequest)) {
      f(withCacheValidators(redirectedTx))
    } else {
      val tx = withCachedPageReferer(redirectedTx)
      resourceFetcher.newResourceAggregatorForCachedPage(tx) match {
        case Some(aggregator) =>
          logger.debug(
            s"Fetching resources of cached page request=${tx.request.requestName} uri=$uri: scenario=${tx.session.scenario}, userId=${tx.session.userId}"
          )
          aggregator.start(tx.session)

        case _ =>
          logger.debug(s"Skipping cached request=${tx.request.requestName} uri=$uri: scenario=${tx.session.scenario}, userId=${tx.session.userId}")
          tx.resourceTx match {
            case Some(resourceTx) => resourceTx.aggregator.onCachedResource(resourceTx, tx)
            case _                => tx.next ! tx.session
          }
      }
    }
  }

  private def executeHttp2WithCache(origTxs: Iterable[HttpTx])(f: Iterable[HttpTx] => Unit): Unit = {
    val cached = scala.collection.mutable.ListBuffer[HttpTx]()
    val nonCached = scala.collection.mutable.ListBuffer[HttpTx]()

    origTxs.foreach { tx =>
      val updatedTx = httpCaches.applyPermanentRedirect(tx)
      if (httpCaches.isFresh(updatedTx.session, updatedTx.request.clientRequest)) {
        cached += updatedTx
      } else {
        nonCached += withCacheValidators(updatedTx)
      }
    }

    f(nonCached)

    cached.foreach { tx =>
      val uri = tx.request.clientRequest.getUri
      resourceFetcher.newResourceAggregatorForCachedPage(tx) match {
        case Some(aggregator) =>
          logger
            .debug(
              s"Fetching resources of cached page request=${tx.request.requestName} uri=$uri: scenario=${tx.session.scenario}, userId=${tx.session.userId}"
            )
          aggregator.start(tx.session)

        case _ =>
          logger.debug(s"Skipping cached request=${tx.request.requestName} uri=$uri: scenario=${tx.session.scenario}, userId=${tx.session.userId}")
          tx.resourceTx match {
            case Some(resourceTx) => resourceTx.aggregator.onCachedResource(resourceTx, tx)
            case _                =>
          }
      }
    }
  }

  def execute(origTx: HttpTx): Unit =
    execute(origTx, responseProcessorFactory)

  def execute(origTxs: Iterable[HttpTx]): Unit =
    execute(origTxs, responseProcessorFactory)

  // the tx completes as a failure without its request being sent
  private def failUnsent(tx: HttpTx, responseProcessorFactory: HttpTx => ResponseProcessor, errorMessage: String): Unit = {
    val now = clock.nowMillis
    // [e]
    //
    // [e]
    responseProcessorFactory(tx).onComplete(
      HttpFailure(
        request = tx.request.clientRequest,
        startTimestamp = now,
        endTimestamp = now,
        errorMessage = errorMessage
      )
    )
  }

  /**
   * @return
   *   what the tx needs a CORS preflight for, if it's a CORS request that needs one (https://fetch.spec.whatwg.org/#main-fetch) and no cached preflight result
   *   allows it
   */
  private def corsPreflight(tx: HttpTx): Option[CorsPreflight] =
    tx.request.requestConfig.cors.flatMap { credentials =>
      val request = tx.request.clientRequest
      Cors.crossOrigin(request).flatMap { origin =>
        val method = request.getMethod.name
        val unsafeHeaderNames = Cors.corsUnsafeRequestHeaderNames(request.getHeaders, realm = request.getRealm != null)
        val include = credentials == Credentials.Include
        if (
          (Cors.isSafelistedMethod(method) && unsafeHeaderNames.isEmpty) ||
          httpCaches.isCorsPreflightCached(tx.currentSession, origin, request.getUri, method, unsafeHeaderNames, include)
        ) {
          None
        } else {
          Some(CorsPreflight(origin, method, unsafeHeaderNames, include))
        }
      }
    }

  // per Fetch, the preflight comes before the HTTP cache lookup of the actual request
  private def executeWithCorsPreflight(tx: HttpTx, responseProcessorFactory: HttpTx => ResponseProcessor)(f: HttpTx => Unit): Unit =
    corsPreflight(tx) match {
      case Some(preflight) =>
        val preflightRequest = Cors.preflightRequest(tx.request.clientRequest, preflight.origin, preflight.unsafeHeaderNames, configuration.core.charset)
        val preflightTx = tx.copy(
          session = tx.currentSession,
          request = tx.request.copy(requestName = preflightRequest.getName, clientRequest = preflightRequest),
          cacheValidators = false
        )
        logger.debug(
          s"Sending CORS preflight request=${preflightTx.request.requestName} uri=${preflightRequest.getUri}: scenario=${tx.session.scenario}, userId=${tx.session.userId}"
        )
        send(
          preflightTx,
          new CorsPreflightResponseProcessor(
            preflightTx,
            preflight,
            httpCaches,
            statsProcessor(preflightTx),
            clock,
            onAllowed = session => {
              tx.resourceTx.foreach(_.aggregator.onCorsPreflight(session))
              f(tx.copy(session = session))
            },
            onRejected = (session, error) => failUnsent(tx.copy(session = session), responseProcessorFactory, s"CORS preflight failed: $error")
          )
        )

      case _ => f(tx)
    }

  def execute(origTx: HttpTx, responseProcessorFactory: HttpTx => ResponseProcessor): Unit =
    executeWithCorsPreflight(origTx, responseProcessorFactory) { corsTx =>
      executeWithCache(corsTx) { tx =>
        if (tx.redirectCount >= tx.request.requestConfig.httpProtocol.responsePart.maxRedirects) {
          failUnsent(tx, responseProcessorFactory, s"Too many redirects, max is ${tx.request.requestConfig.httpProtocol.responsePart.maxRedirects}")
        } else {
          logger.debug(
            s"Sending request=${tx.request.requestName} uri=${tx.request.clientRequest.getUri}: scenario=${tx.session.scenario}, userId=${tx.session.userId}"
          )
          send(tx, responseProcessorFactory(tx))
        }
      }
    }

  private def send(tx: HttpTx, responseProcessor: ResponseProcessor): Unit = {
    // [e]
    //
    // [e]

    val clientRequest = tx.request.clientRequest
    val clientId = tx.session.userId
    val shared = tx.request.requestConfig.httpProtocol.enginePart.shareConnections
    val listener = new GatlingHttpListener(tx, coreComponents.clock, responseProcessor)
    val userSslContexts = SslContextSupport.sslContextsOrNull(tx.session)

    throttler match {
      case Some(th) if tx.request.requestConfig.throttled =>
        th ! Throttler.Command.ThrottledRequest(
          tx.session.scenario,
          () => httpEngine.executeRequest(clientRequest, clientId, shared, tx.session.eventLoop, listener, userSslContexts)
        )
      case _ =>
        httpEngine.executeRequest(clientRequest, clientId, shared, tx.session.eventLoop, listener, userSslContexts)
    }
  }

  private def execute(origTxs: Iterable[HttpTx], responseProcessorFactory: HttpTx => ResponseProcessor): Unit = {
    // txs that need a CORS preflight leave the batch
    val (preflightedTxs, batchedTxs) = origTxs.partition(corsPreflight(_).isDefined)
    preflightedTxs.foreach(execute(_, responseProcessorFactory))
    if (batchedTxs.nonEmpty) {
      executeHttp2Batch(batchedTxs, responseProcessorFactory)
    }
  }

  private def executeHttp2Batch(origTxs: Iterable[HttpTx], responseProcessorFactory: HttpTx => ResponseProcessor): Unit =
    executeHttp2WithCache(origTxs) { txs =>
      val headTx = txs.head
      txs.foreach(tx =>
        logger.debug(
          s"Sending request=${tx.request.requestName} uri=${tx.request.clientRequest.getUri} scenario=${tx.session.scenario}, userId=${tx.session.userId}"
        )
      )
      val requestsAndListeners = txs.map { tx =>
        // [e]
        //
        // [e]
        val listener: HttpListener = new GatlingHttpListener(tx, coreComponents.clock, responseProcessorFactory(tx))
        new Pair(tx.request.clientRequest, listener)
      }
      val clientId = headTx.session.userId
      val shared = headTx.request.requestConfig.httpProtocol.enginePart.shareConnections
      val userSslContexts = SslContextSupport.sslContextsOrNull(headTx.session)

      throttler match {
        case Some(th) if txs.head.request.requestConfig.throttled =>
          th ! Throttler.Command.ThrottledRequest(
            headTx.session.scenario,
            () => httpEngine.executeHttp2Requests(requestsAndListeners, clientId, shared, headTx.session.eventLoop, userSslContexts)
          )
        case _ =>
          httpEngine.executeHttp2Requests(requestsAndListeners, clientId, shared, headTx.session.eventLoop, userSslContexts)
      }
    }

  private val responseProcessorFactory: HttpTx => ResponseProcessor = tx =>
    tx.resourceTx match {
      case Some(resourceTx) => newResourceResponseProcessor(tx, resourceTx)
      case _                => newRootResponseProcessor(tx)
    }

  private def newRootResponseProcessor(tx: HttpTx): ResponseProcessor =
    new DefaultResponseProcessor(
      tx,
      sessionProcessor = new RootSessionProcessor(
        tx.silent,
        tx.request.clientRequest,
        tx.request.requestConfig.checks,
        tx.request.requestConfig.postChecks,
        httpCaches,
        httpProtocol,
        Cors.includeCredentials(tx.request.requestConfig.cors, tx.request.clientRequest)
      ),
      statsProcessor = statsProcessor(tx),
      nextExecutor = new RootNextExecutor(tx, resourceFetcher, this),
      configuration.core.charset
    )

  private def newResourceResponseProcessor(tx: HttpTx, resourceTx: ResourceTx): ResponseProcessor =
    new DefaultResponseProcessor(
      tx = tx.copy(session = resourceTx.aggregator.currentSession),
      sessionProcessor = new ResourceSessionProcessor(
        tx.silent,
        tx.request.clientRequest,
        tx.request.requestConfig.checks,
        tx.request.requestConfig.postChecks,
        httpCaches,
        httpProtocol,
        Cors.includeCredentials(tx.request.requestConfig.cors, tx.request.clientRequest)
      ),
      statsProcessor = statsProcessor(tx),
      nextExecutor = new ResourceNextExecutor(tx, resourceTx),
      configuration.core.charset
    )

  def statsProcessor(tx: HttpTx): StatsProcessor =
    if (tx.silent) NoopStatsProcessor else defaultStatsProcessor
}
