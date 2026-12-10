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

package io.gatling.http.engine.response

import java.nio.charset.Charset

import scala.util.control.NonFatal

import io.gatling.commons.stats.{ KO, OK }
import io.gatling.commons.util.Throwables._
import io.gatling.commons.validation._
import io.gatling.core.session.Session
import io.gatling.core.util.NameGen
import io.gatling.http.auth.DigestAuthSupport
import io.gatling.http.cache.HttpContentCacheSupport
import io.gatling.http.client.Request
import io.gatling.http.client.realm.DigestRealm
import io.gatling.http.cors.{ Cors, Credentials }
import io.gatling.http.engine.tx.HttpTx
import io.gatling.http.response.{ HttpFailure, HttpResult, Response }
import io.gatling.http.util.HttpHelper
import io.gatling.http.util.HttpHelper.resolveFromUri

import com.typesafe.scalalogging.StrictLogging
import io.netty.handler.codec.http.{ HttpHeaderNames, HttpHeaderValues, HttpResponseStatus }
import io.netty.handler.codec.http.HttpHeaderNames.AUTHORIZATION

sealed trait ProcessorResult
final case class Proceed(newSession: Session, error: Option[String]) extends ProcessorResult
final case class FollowUp(followUpTx: HttpTx) extends ProcessorResult
final case class Crash(error: String) extends ProcessorResult
final case class CorsFailure(newSession: Session, error: String) extends ProcessorResult

object ResponseProcessor extends StrictLogging {
  // validators added by the cache belong to the stored response of the original request, the follow-up gets its own when sent
  private def followUpRequest(tx: HttpTx, request: Request): Request =
    if (tx.cacheValidators) HttpContentCacheSupport.removeValidators(request) else request

  // every response to a CORS request is checked, redirects included
  private def corsCheck(tx: HttpTx, response: Response): Option[String] =
    for {
      credentials <- tx.request.requestConfig.cors
      origin <- Cors.crossOrigin(tx.request.clientRequest)
      error <- Cors.checkResponse(response.headers, origin, include = credentials == Credentials.Include)
    } yield error

  def processResponse(tx: HttpTx, sessionProcessor: SessionProcessor, defaultCharset: Charset, response: Response): ProcessorResult =
    try {
      corsCheck(tx, response) match {
        case Some(corsError) =>
          CorsFailure(sessionProcessor.updatedCorsFailedSession(tx.currentSession, response), s"CORS check failed: $corsError")
        case _ =>
          processCorsCheckedResponse(tx, sessionProcessor, defaultCharset, response)
      }
    } catch {
      case NonFatal(t) =>
        logger.error(
          s"ResponseProcessor crashed while handling response ${response.status} on session=${tx.currentSession} request=${tx.request.requestName}: ${tx.request.clientRequest}, forwarding",
          t
        )
        Crash(t.detailedMessage)
    }

  @SuppressWarnings(Array("org.wartremover.warts.IsInstanceOf"))
  private def processCorsCheckedResponse(tx: HttpTx, sessionProcessor: SessionProcessor, defaultCharset: Charset, response: Response): ProcessorResult =
    if (HttpHelper.isRedirect(response.status) && tx.request.requestConfig.followRedirect) {
      if (tx.redirectCount >= tx.request.requestConfig.httpProtocol.responsePart.maxRedirects) {
        Crash(s"Too many redirects, max is ${tx.request.requestConfig.httpProtocol.responsePart.maxRedirects}")
      } else {
        val location = response.headers.get(HttpHeaderNames.LOCATION)
        if (location == null) {
          Crash("Redirect status, yet no Location header")
        } else {
          val redirectUri = resolveFromUri(tx.request.clientRequest.getUri, location)
          val newSession = sessionProcessor.updatedRedirectSession(tx.currentSession, response, redirectUri)
          val newRedirectCount = tx.redirectCount + 1
          val redirectRequest =
            FollowUpProcessor.redirectRequest(
              tx.request.requestName,
              tx.request.clientRequest,
              newSession,
              response.status,
              response.headers,
              tx.request.requestConfig.httpProtocol,
              redirectUri,
              defaultCharset,
              newRedirectCount,
              tx.request.requestConfig.cors
            )
          FollowUp(
            tx.copy(
              session = newSession,
              request = tx.request.copy(clientRequest = followUpRequest(tx, redirectRequest)),
              redirectCount = newRedirectCount,
              cacheValidators = false
            )
          )
        }
      }
    } else if (
      response.status == HttpResponseStatus.EXPECTATION_FAILED &&
      tx.request.clientRequest.getHeaders.containsValue(HttpHeaderNames.EXPECT, HttpHeaderValues.CONTINUE, true)
    ) {
      // reported like redirects, the request being sent again without expectation as a follow-up
      val newSession = sessionProcessor.updatedExpectationFailedSession(tx.currentSession, response)
      val retryRequest =
        FollowUpProcessor.expectationFailedRequest(
          tx.request.clientRequest,
          newSession,
          tx.request.requestConfig.httpProtocol,
          defaultCharset,
          tx.request.requestConfig.cors
        )
      FollowUp(
        tx.copy(
          session = newSession,
          request = tx.request.copy(clientRequest = followUpRequest(tx, retryRequest)),
          cacheValidators = false
        )
      )
    } else {
      def proceed: ProcessorResult = {
        val (newSession, errorMessage) = sessionProcessor.updatedSession(tx.currentSession, response)
        Proceed(newSession, errorMessage)
      }

      tx.request.clientRequest.getRealm match {
        // only parse the challenges when they can be used
        case digestRealm: DigestRealm if response.status == HttpResponseStatus.UNAUTHORIZED =>
          val digestAuthChallenges = DigestAuthSupport.extractChallenges(response.headers, tx.request.clientRequest.getUri)
          if (digestAuthChallenges.nonEmpty && (digestAuthChallenges.exists(_.stale) || !tx.request.clientRequest.getHeaders.contains(AUTHORIZATION))) {
            val newSession = sessionProcessor.updatedDigestChallengeSession(tx.session, response, digestAuthChallenges)

            val challengeRequest =
              FollowUpProcessor.digestChallengeRequest(
                tx.request.requestName,
                tx.request.clientRequest,
                newSession,
                tx.request.requestConfig.httpProtocol,
                digestRealm,
                defaultCharset,
                tx.request.requestConfig.cors
              )
            FollowUp(
              tx.copy(
                session = newSession,
                request = tx.request.copy(clientRequest = followUpRequest(tx, challengeRequest)),
                cacheValidators = false
              )
            )
          } else {
            // otherwise we have non stale challenges while we've already tried to send an Authorization header,
            // this means invalid credentials => let's fail
            proceed
          }

        case _ => proceed
      }
    }

  def processFailure(tx: HttpTx, sessionProcessor: SessionProcessor, statsProcessor: StatsProcessor, failure: HttpFailure): Session = {
    val sessionWithUpdatedStats = sessionProcessor.updateSessionCrashed(tx.session, failure.startTimestamp, failure.endTimestamp)
    try {
      statsProcessor.reportStats(tx.fullRequestName, sessionWithUpdatedStats, KO, failure, Some(failure.errorMessage))
    } catch {
      case NonFatal(t) =>
        logger.error(
          s"ResponseProcessor crashed while handling failure $failure on session=${tx.session} request=${tx.request.requestName}: ${tx.request.clientRequest}, forwarding",
          t
        )
    }
    sessionWithUpdatedStats
  }
}

trait ResponseProcessor {
  def onComplete(result: HttpResult): Unit
}

final class DefaultResponseProcessor(
    tx: HttpTx,
    sessionProcessor: SessionProcessor,
    statsProcessor: StatsProcessor,
    nextExecutor: NextExecutor,
    defaultCharset: Charset
) extends ResponseProcessor
    with NameGen {
  def onComplete(result: HttpResult): Unit =
    result match {
      case rawResponse: Response =>
        applyResponseTransformer(rawResponse, tx.currentSession) match {
          case Success((response, session)) =>
            val result = ResponseProcessor.processResponse(tx.copy(session = session), sessionProcessor, defaultCharset, response)
            proceed(response, result)

          case Failure(errorMessage) =>
            proceed(rawResponse, Crash(errorMessage))
        }

      case failure: HttpFailure =>
        val newSession = ResponseProcessor.processFailure(tx, sessionProcessor, statsProcessor, failure)
        nextExecutor.executeNextOnCrash(newSession)
    }

  private def proceed(response: Response, result: ProcessorResult): Unit =
    result match {
      case Proceed(newSession, errorMessage) =>
        // different from tx.status because tx could be silent
        val status = if (errorMessage.isDefined) KO else OK
        statsProcessor.reportStats(tx.fullRequestName, newSession, status, response, errorMessage)
        // [e]
        //
        // [e]
        nextExecutor.executeNext(newSession, status, response)

      case FollowUp(followUpTx) =>
        statsProcessor.reportStats(tx.fullRequestName, followUpTx.currentSession, OK, response, None)
        nextExecutor.executeFollowUp(followUpTx)

      case Crash(errorMessage) =>
        val newSession = sessionProcessor.updateSessionCrashed(tx.currentSession, response.startTimestamp, response.endTimestamp)
        statsProcessor.reportStats(tx.fullRequestName, newSession, KO, response, Some(errorMessage))
        nextExecutor.executeNextOnCrash(newSession)

      case CorsFailure(newSession, errorMessage) =>
        statsProcessor.reportStats(tx.fullRequestName, newSession, KO, response, Some(errorMessage))
        nextExecutor.executeNextOnCrash(newSession)
    }

  private def applyResponseTransformer(originalResponse: Response, originalSession: Session): Validation[(Response, Session)] =
    tx.request.requestConfig.responseTransformer match {
      case Some(transformer) =>
        safely("Response transformer crashed: " + _) {
          transformer(originalResponse, originalSession)
        }
      case _ => (originalResponse, originalSession).success
    }
}
