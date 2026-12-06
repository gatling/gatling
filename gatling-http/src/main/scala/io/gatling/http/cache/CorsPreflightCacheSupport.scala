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

import io.gatling.commons.util.Clock
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session.{ Session, SessionPrivateAttributes }
import io.gatling.core.util.cache.SessionCacheHandler
import io.gatling.http.client.uri.Uri
import io.gatling.http.cors.CorsPreflightResult

private[cache] final case class CorsPreflightCacheKey(origin: String, url: String)

private[http] object CorsPreflightCacheSupport {
  val CorsPreflightCacheAttributeName: String = SessionPrivateAttributes.generatePrivateAttribute("http.cache.corsPreflight")
}

/**
 * Per virtual user CORS-preflight cache, one result per origin and URL like Chrome: a new preflight replaces the previous result.
 */
private[cache] trait CorsPreflightCacheSupport {
  import CorsPreflightCacheSupport._

  def configuration: GatlingConfiguration
  def clock: Clock

  private[this] val corsPreflightCacheHandler =
    new SessionCacheHandler[CorsPreflightCacheKey, CorsPreflightResult](CorsPreflightCacheAttributeName, configuration.http.perUserCacheMaxCapacity)

  def isCorsPreflightCached(session: Session, origin: String, uri: Uri, method: String, unsafeHeaderNames: List[String], include: Boolean): Boolean =
    corsPreflightCacheHandler.enabled &&
      corsPreflightCacheHandler
        .getEntry(session, CorsPreflightCacheKey(origin, uri.toUrl))
        .exists(_.allows(method, unsafeHeaderNames, include, clock.nowMillis))

  def cacheCorsPreflight(session: Session, origin: String, uri: Uri, result: CorsPreflightResult): Session =
    if (corsPreflightCacheHandler.enabled) {
      val key = CorsPreflightCacheKey(origin, uri.toUrl)
      // remove first so the key moves to the end of the eviction queue instead of being queued twice
      val sessionWithoutStaleResult = corsPreflightCacheHandler.removeEntry(session, key)
      if (result.expires > clock.nowMillis) {
        corsPreflightCacheHandler.addEntry(sessionWithoutStaleResult, key, result)
      } else {
        sessionWithoutStaleResult
      }
    } else {
      session
    }
}
