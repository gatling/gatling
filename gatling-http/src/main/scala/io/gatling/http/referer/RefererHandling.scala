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

package io.gatling.http.referer

import io.gatling.core.session.{ Session, SessionPrivateAttributes }
import io.gatling.http.client.Request
import io.gatling.http.client.referrer.Referrer
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.util.HttpHelper.isAjax

private[http] object RefererHandling {
  private val RefererAttributeName = SessionPrivateAttributes.generatePrivateAttribute("http.referer")

  def storedReferrerOrNull(session: Session): Referrer = session.attributeOrNull[Referrer](RefererAttributeName)

  def storeReferrer(session: Session, referrer: Referrer): Session = session.set(RefererAttributeName, referrer)

  /**
   * The last fetched HTML page becomes the document the next requests are sent on behalf of, with the referrer policy it defines, or else the browsers' default
   * one. A 304 page has the policies of its stored response.
   *
   * @param document
   *   the policies of the page, or of its stored response for a 304
   */
  def storeReferer(request: Request, document: Option[DocumentReferrerPolicies], protocol: HttpProtocol): Session => Session =
    if (protocol.requestPart.autoReferer && !isAjax(request.getHeaders)) {
      document match {
        case Some(documentPolicies) => _.set(RefererAttributeName, Referrer.forDocument(request.getUri, documentPolicies.policy))
        case _                      => Session.Identity
      }
    } else {
      Session.Identity
    }
}
