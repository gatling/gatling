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

package io.gatling.http.cache

import scala.annotation.tailrec
import scala.jdk.CollectionConverters._

import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session.{ Session, SessionPrivateAttributes }
import io.gatling.core.util.cache.SessionCacheHandler
import io.gatling.http.client.{ Request, RequestBuilder }
import io.gatling.http.client.referrer.{ Referrer, ReferrerPolicy }
import io.gatling.http.client.uri.Uri
import io.gatling.http.cookie.CookieSupport
import io.gatling.http.engine.tx.HttpTx

import io.netty.handler.codec.http.HttpHeaderNames

private[cache] object PermanentRedirectCacheKey {
  def apply(request: Request): PermanentRedirectCacheKey =
    new PermanentRedirectCacheKey(request.getUri, Cookies(request.getCookies))
}

private[cache] final case class PermanentRedirectCacheKey(uri: Uri, cookies: Cookies)

/**
 * @param location
 *   the redirect location
 * @param referrerPolicy
 *   the policy the redirect response's Referrer-Policy header defines, if any: Chrome still applies it when replaying the cached redirect
 */
private[cache] final case class PermanentRedirect(location: Uri, referrerPolicy: Option[ReferrerPolicy])

private[cache] object PermanentRedirectCacheSupport {
  val HttpPermanentRedirectCacheAttributeName: String = SessionPrivateAttributes.generatePrivateAttribute("http.cache.redirects")
}

private[cache] trait PermanentRedirectCacheSupport {
  import PermanentRedirectCacheSupport._

  def configuration: GatlingConfiguration

  private[this] val httpPermanentRedirectCacheHandler =
    new SessionCacheHandler[PermanentRedirectCacheKey, PermanentRedirect](HttpPermanentRedirectCacheAttributeName, configuration.http.perUserCacheMaxCapacity)

  def addRedirect(session: Session, from: Request, to: Uri, referrerPolicy: Option[ReferrerPolicy]): Session =
    if (httpPermanentRedirectCacheHandler.enabled) {
      httpPermanentRedirectCacheHandler.addEntry(session, PermanentRedirectCacheKey(from), PermanentRedirect(to, referrerPolicy))
    } else {
      session
    }

  /**
   * @return
   *   the cached redirect chain, in order, if any
   */
  private[this] def permanentRedirect(session: Session, request: Request, maxRedirects: Int): Option[List[PermanentRedirect]] = {
    @tailrec
    def permanentRedirectRec(from: PermanentRedirectCacheKey, reversedHops: List[PermanentRedirect]): Option[List[PermanentRedirect]] =
      httpPermanentRedirectCacheHandler.getEntry(session, from) match {
        case Some(hop) if reversedHops.sizeIs < maxRedirects =>
          permanentRedirectRec(new PermanentRedirectCacheKey(hop.location, from.cookies), hop :: reversedHops)

        case _ =>
          reversedHops match {
            case Nil => None
            case _   => Some(reversedHops.reverse)
          }
      }

    permanentRedirectRec(PermanentRedirectCacheKey(request), Nil)
  }

  /**
   * The referrer of the request sent to the last hop: each hop recomputes the Referer, with the cached redirect response's policy if any, and can turn the
   * Origin into "null", like FollowUpProcessor does.
   */
  private[this] def redirectReferrer(request: Request, hops: List[PermanentRedirect]): Referrer = {
    val (referrer, from) = hops.init.foldLeft((request.getReferrer, request.getUri)) { case ((referrer, from), hop) =>
      (referrer.redirect(from, hop.location, hop.referrerPolicy.orNull).resolve(hop.location), hop.location)
    }
    val lastHop = hops.last
    referrer.redirect(from, lastHop.location, lastHop.referrerPolicy.orNull)
  }

  private[this] def redirectRequest(
      requestName: String,
      request: Request,
      hops: List[PermanentRedirect],
      session: Session,
      redirectCount: Int,
      namingStrategy: (Uri, String, Int) => String
  ): Request = {
    val redirectUri = hops.last.location
    // copy, as the original request, such as the inferred resources ones, can be shared amongst virtual users and must never be mutated
    val headers = request.getHeaders.copy().remove(HttpHeaderNames.COOKIE)
    // recomputed from the referrer
    val referrer = Option(request.getReferrer).map { _ =>
      headers.remove(HttpHeaderNames.REFERER).remove(HttpHeaderNames.ORIGIN)
      redirectReferrer(request, hops)
    }
    // https://fetch.spec.whatwg.org/#http-redirect-fetch: credentials must not leak to another origin
    val sameOrigin = request.getUri.isSameBase(redirectUri)
    if (!sameOrigin) {
      headers.remove(HttpHeaderNames.AUTHORIZATION)
    } else if (request.getUserCookieHeader != null) {
      // the Cookie header the user set has neither domain nor path, so it's only kept for the same origin
      headers.set(HttpHeaderNames.COOKIE, request.getUserCookieHeader)
    }

    new RequestBuilder(namingStrategy(redirectUri, requestName, redirectCount), request.getMethod, redirectUri, request.getNameResolver)
      .setHeaders(headers)
      .setCookies(CookieSupport.getStoredCookies(session, redirectUri).asJava)
      .setBodyBuilder(if (request.getBody != null) request.getBody.newBuilder else null)
      .setRequestTimeout(request.getRequestTimeout)
      .setAutoOrigin(request.isAutoOrigin)
      .setReferrer(referrer.orNull)
      .setLocalAddresses(request.getLocalAddresses)
      .setRealm(if (sameOrigin) request.getRealm else null)
      .setProxyServer(request.getProxyServer)
      .setSignatureCalculator(request.getSignatureCalculator)
      .setHttp2Enabled(request.isHttp2Enabled)
      .setHttp2PriorKnowledge(request.getHttp2PriorKnowledge)
      .setWsSubprotocol(request.getWsSubprotocol)
      .setDefaultCharset(configuration.core.charset)
      .build
  }

  def applyPermanentRedirect(origTx: HttpTx): HttpTx = {
    val httpProtocol = origTx.request.requestConfig.httpProtocol
    // only the target is cached, not the redirect response, so the CORS check and the origin tainting of the hops of a CORS request couldn't apply
    if (
      httpProtocol.requestPart.cache && httpPermanentRedirectCacheHandler.enabled && origTx.request.requestConfig.cors.isEmpty &&
      // most virtual users never hit a permanent redirect: don't build a cache key for every request
      httpPermanentRedirectCacheHandler.cacheExists(origTx.session)
    ) {
      permanentRedirect(origTx.session, origTx.request.clientRequest, httpProtocol.responsePart.maxRedirects) match {
        case Some(hops) =>
          val newRedirectCount = origTx.redirectCount + hops.size
          val newClientRequest = redirectRequest(
            origTx.request.requestName,
            origTx.request.clientRequest,
            hops,
            origTx.session,
            newRedirectCount,
            httpProtocol.responsePart.redirectNamingStrategy
          )

          origTx.copy(
            request = origTx.request.copy(clientRequest = newClientRequest),
            redirectCount = newRedirectCount
          )

        case _ => origTx
      }
    } else {
      origTx
    }
  }
}
