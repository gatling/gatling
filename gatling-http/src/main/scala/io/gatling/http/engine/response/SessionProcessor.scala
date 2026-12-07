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

import io.gatling.commons.stats.{ KO, OK, Status }
import io.gatling.core.session.{ Expression, Session }
import io.gatling.http.auth.{ DigestAuth, DigestAuthSupport }
import io.gatling.http.cache.{ Http2PriorKnowledgeSupport, HttpCaches }
import io.gatling.http.check.HttpCheck
import io.gatling.http.client.Request
import io.gatling.http.client.referrer.ReferrerPolicy
import io.gatling.http.client.uri.Uri
import io.gatling.http.cookie.CookieSupport
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.referer.{ DocumentReferrerPolicies, RefererHandling }
import io.gatling.http.response.Response
import io.gatling.http.util.HttpHelper

import io.netty.handler.codec.http.HttpResponseStatus

sealed abstract class SessionProcessor(
    silent: Boolean,
    request: Request,
    checks: List[HttpCheck],
    postChecks: List[Expression[Session]],
    httpCaches: HttpCaches,
    httpProtocol: HttpProtocol,
    // the credentials mode can forbid storing the response cookies
    includeCredentials: Boolean
) {
  private def storeCookies(session: Session, response: Response): Session =
    if (includeCredentials) {
      CookieSupport.storeCookies(session, request.getUri, response.cookies, response.endTimestamp)
    } else {
      session
    }

  def updateSessionCrashed(session: Session, startTimestamp: Long, endTimestamp: Long): Session =
    updateSessionStats(session, startTimestamp, endTimestamp, KO)

  private def updateSessionStats(session: Session, startTimestamp: Long, endTimestamp: Long, status: Status): Session =
    if (silent) {
      session
    } else {
      val sessionWithUpdatedStatus =
        if (status == KO) {
          session.markAsFailed
        } else {
          session
        }

      updateGroupRequestTimings(sessionWithUpdatedStatus, startTimestamp, endTimestamp)
    }

  def updatedSession(session: Session, response: Response): (Session, Option[String]) = {
    def updateSessionAfterChecks(s1: Session, status: Status): Session = {
      val s2 = storeCookies(s1, response)
      val document = DocumentReferrerPolicies(response, httpProtocol)
      // the stored response is updated first, so that a 304 page has the policies its stored response has, updated with its header fields
      val s3 = httpCaches.cacheContent(s2, httpProtocol, request, response.status, response.headers, document)
      val s4 = updateReferer(s3, response, document)
      updateSessionStats(s4, response.startTimestamp, response.endTimestamp, status)
    }

    val (sessionWithCheckSavedValues, checkError) = CheckProcessor.check(session, response, checks, postChecks)
    val sessionWithHttp2PriorKnowledge =
      if (httpProtocol.enginePart.enableHttp2) {
        Http2PriorKnowledgeSupport.updateSessionHttp2PriorKnowledge(sessionWithCheckSavedValues, httpProtocol, response)
      } else {
        sessionWithCheckSavedValues
      }

    val newStatus = if (checkError.isDefined) KO else OK
    val newSession = updateSessionAfterChecks(sessionWithHttp2PriorKnowledge, newStatus)
    (newSession, checkError.map(_.message))
  }

  def updatedRedirectSession(session: Session, response: Response, redirectUri: Uri): Session = {
    val sessionWithCookieStoreUpdate = storeCookies(session, response)
    val sessionWithGroupUpdate = updateSessionStats(sessionWithCookieStoreUpdate, response.startTimestamp, response.endTimestamp, OK)
    cacheRedirect(sessionWithGroupUpdate, response, redirectUri)
  }

  def updatedExpectationFailedSession(session: Session, response: Response): Session = {
    val sessionWithCookieStoreUpdate = storeCookies(session, response)
    updateSessionStats(sessionWithCookieStoreUpdate, response.startTimestamp, response.endTimestamp, OK)
  }

  def updatedDigestChallengeSession(session: Session, response: Response, challenges: Seq[DigestAuth.Challenge]): Session = {
    val sessionWithCookieStoreUpdate = storeCookies(session, response)
    val sessionWihUpdatedStore = DigestAuthSupport.storeChallenges(sessionWithCookieStoreUpdate, challenges)
    updateSessionStats(sessionWihUpdatedStore, response.startTimestamp, response.endTimestamp, OK)
  }

  /**
   * The response failed the CORS check: the page's script only sees a network error, so no checks, no caching, no redirect, but Chrome still stores the cookies
   * when the credentials mode allows it.
   */
  def updatedCorsFailedSession(session: Session, response: Response): Session =
    updateSessionStats(storeCookies(session, response), response.startTimestamp, response.endTimestamp, KO)

  private def cacheRedirect(session: Session, response: Response, redirectUri: Uri): Session =
    if (httpProtocol.requestPart.cache && HttpHelper.isPermanentRedirect(response.status)) {
      httpCaches.addRedirect(session, request, redirectUri, Option(ReferrerPolicy.parse(response.headers.getAll(ReferrerPolicy.REFERRER_POLICY))))
    } else {
      session
    }

  protected def updateReferer(session: Session, response: Response, document: Option[DocumentReferrerPolicies]): Session
  protected def updateGroupRequestTimings(session: Session, startTimestamp: Long, endTimestamp: Long): Session
}

final class RootSessionProcessor(
    silent: Boolean,
    request: Request,
    checks: List[HttpCheck],
    postChecks: List[Expression[Session]],
    httpCaches: HttpCaches,
    httpProtocol: HttpProtocol,
    includeCredentials: Boolean
) extends SessionProcessor(
      silent,
      request,
      checks,
      postChecks,
      httpCaches,
      httpProtocol,
      includeCredentials
    ) {
  override protected def updateReferer(session: Session, response: Response, document: Option[DocumentReferrerPolicies]): Session = {
    val pageDocument =
      if (response.status == HttpResponseStatus.NOT_MODIFIED) httpCaches.contentCacheEntry(session, request).flatMap(_.document).orElse(document)
      else document
    RefererHandling.storeReferer(request, pageDocument, httpProtocol)(session)
  }

  override protected def updateGroupRequestTimings(session: Session, startTimestamp: Long, endTimestamp: Long): Session =
    session.logGroupRequestTimings(startTimestamp, endTimestamp)
}

final class ResourceSessionProcessor(
    silent: Boolean,
    request: Request,
    checks: List[HttpCheck],
    postChecks: List[Expression[Session]],
    httpCaches: HttpCaches,
    httpProtocol: HttpProtocol,
    includeCredentials: Boolean
) extends SessionProcessor(
      silent,
      request,
      checks,
      postChecks,
      httpCaches,
      httpProtocol,
      includeCredentials
    ) {
  override protected def updateReferer(session: Session, response: Response, document: Option[DocumentReferrerPolicies]): Session = session

  override protected def updateGroupRequestTimings(session: Session, startTimestamp: Long, endTimestamp: Long): Session = session
}
