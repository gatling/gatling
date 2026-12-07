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

import io.gatling.http.client.referrer.ReferrerPolicy
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.response.Response
import io.gatling.http.util.HttpHelper.isHtml

import io.netty.handler.codec.http.HttpHeaders

private[http] object DocumentReferrerPolicies {
  def headerPolicy(headers: HttpHeaders): Option[ReferrerPolicy] = Option(ReferrerPolicy.parse(headers.getAll(ReferrerPolicy.REFERRER_POLICY)))

  /**
   * @return
   *   the policies of an HTML page, if autoReferer is enabled, the `<meta name="referrer">` elements only being honored with inferHtmlResources as otherwise
   *   the body isn't buffered
   */
  def apply(response: Response, protocol: HttpProtocol): Option[DocumentReferrerPolicies] =
    if (protocol.requestPart.autoReferer && isHtml(response.headers)) {
      val meta = if (protocol.responsePart.inferHtmlResources) MetaReferrerPolicy.find(response.body.chars) else None
      Some(new DocumentReferrerPolicies(headerPolicy(response.headers), meta))
    } else {
      None
    }
}

/**
 * The referrer policies an HTML page defines, kept with its stored response so that the page can still be the referrer of the next requests when it's reused
 * from the cache.
 *
 * @param header
 *   the policy its Referrer-Policy header defines, if any
 * @param meta
 *   the policy its `<meta name="referrer">` elements define, if any
 */
private[http] final case class DocumentReferrerPolicies(header: Option[ReferrerPolicy], meta: Option[ReferrerPolicy]) {
  def policy: ReferrerPolicy = meta.orElse(header).getOrElse(ReferrerPolicy.DEFAULT)

  // like Chrome, a 304 updates the stored response's header fields, but not its body
  def updatedWith(notModifiedHeaders: HttpHeaders): DocumentReferrerPolicies =
    copy(header = DocumentReferrerPolicies.headerPolicy(notModifiedHeaders).orElse(header))
}
