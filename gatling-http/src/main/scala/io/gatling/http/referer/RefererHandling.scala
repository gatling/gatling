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
import io.gatling.http.client.referrer.{ Referrer, ReferrerPolicy }
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.response.Response
import io.gatling.http.util.HttpHelper.{ isAjax, isHtml }

private[http] object RefererHandling {
  private val RefererAttributeName = SessionPrivateAttributes.generatePrivateAttribute("http.referer")

  def getStoredReferrer(session: Session): Option[Referrer] = session(RefererAttributeName).asOption[Referrer]

  def storeReferrer(session: Session, referrer: Referrer): Session = session.set(RefererAttributeName, referrer)

  /**
   * The last fetched HTML page becomes the document the next requests are sent on behalf of, with the referrer policy its `<meta name="referrer">` elements
   * define, only honored with inferHtmlResources as otherwise the body isn't buffered, or else its Referrer-Policy header, or else the browsers' default one.
   */
  def storeReferer(request: Request, response: Response, protocol: HttpProtocol): Session => Session =
    if (protocol.requestPart.autoReferer && isHtml(response.headers) && !isAjax(request.getHeaders)) {
      val metaPolicy = if (protocol.responsePart.inferHtmlResources) MetaReferrerPolicy.find(response.body.chars) else None
      val policy = metaPolicy
        .orElse(Option(ReferrerPolicy.parse(response.headers.getAll(ReferrerPolicy.REFERRER_POLICY))))
        .getOrElse(ReferrerPolicy.DEFAULT)
      _.set(RefererAttributeName, Referrer.forDocument(request.getUri, policy))
    } else {
      Session.Identity
    }
}
