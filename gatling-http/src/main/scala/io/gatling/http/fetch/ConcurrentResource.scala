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

package io.gatling.http.fetch

import io.gatling.core.session.Session
import io.gatling.http.client.referrer.{ Referrer, ReferrerPolicy }
import io.gatling.http.client.uri.Uri
import io.gatling.http.referer.RefererHandling

/**
 * How the referrer of an inferred resource differs from the page's one, the defaults meaning the page's URL and referrer policy
 *
 * @param url
 *   the URL of the referrer, such as the stylesheet importing the resource, instead of the page's one
 * @param policy
 *   the referrer policy, such as the one of the importing stylesheet, instead of the page's one
 */
private[gatling] final case class ResourceReferrer(url: Option[Uri], policy: Option[ReferrerPolicy])

private[gatling] object ResourceReferrer {
  val Page: ResourceReferrer = ResourceReferrer(None, None)
}

private[gatling] sealed abstract class ConcurrentResource extends Product with Serializable {
  def uri: Uri
  def referrer: ResourceReferrer
  val url: String = uri.toString

  // the request is computed from the page's referrer, as autoReferer stored it
  def referrerSession(session: Session): Session =
    if (referrer == ResourceReferrer.Page) {
      session
    } else {
      val pageReferrer = RefererHandling.storedReferrerOrNull(session)
      if (pageReferrer == null) {
        session
      } else {
        RefererHandling.storeReferrer(
          session,
          Referrer.forDocument(referrer.url.getOrElse(pageReferrer.getReferrer), referrer.policy.getOrElse(pageReferrer.getPolicy))
        )
      }
    }
}

private[gatling] final case class CssResource(uri: Uri, referrer: ResourceReferrer) extends ConcurrentResource

private[gatling] final case class BasicResource(uri: Uri, referrer: ResourceReferrer) extends ConcurrentResource
