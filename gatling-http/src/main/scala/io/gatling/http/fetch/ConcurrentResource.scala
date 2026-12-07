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

import io.gatling.commons.validation.Validation
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session._
import io.gatling.http.cache.HttpCaches
import io.gatling.http.client.referrer.{ Referrer, ReferrerPolicy }
import io.gatling.http.client.uri.Uri
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.referer.RefererHandling
import io.gatling.http.request.HttpRequest
import io.gatling.http.request.builder.Http
import io.gatling.http.request.builder.RequestBuilder._

import io.netty.handler.codec.http.HttpHeaderNames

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
  def acceptHeader: Expression[String]
  val url: String = uri.toString

  // the request is computed from the page's referrer, as autoReferer stored it
  private def referrerSession(session: Session): Session =
    if (referrer == ResourceReferrer.Page) {
      session
    } else {
      RefererHandling.getStoredReferrer(session) match {
        case Some(pageReferrer) =>
          RefererHandling.storeReferrer(
            session,
            Referrer.forDocument(referrer.url.getOrElse(pageReferrer.getReferrer), referrer.policy.getOrElse(pageReferrer.getPolicy))
          )
        case _ => session
      }
    }

  def toRequest(
      session: Session,
      httpCaches: HttpCaches,
      httpProtocol: HttpProtocol,
      throttled: Boolean,
      configuration: GatlingConfiguration
  ): Validation[HttpRequest] = {
    val requestName = httpProtocol.responsePart.inferredHtmlResourcesNaming(uri)
    val httpRequestDef =
      new Http(requestName.expressionSuccess)
        .get(uri)
        .header(HttpHeaderNames.ACCEPT, acceptHeader)
        // browsers fetch inferred resources (images, scripts, stylesheets...) in no-cors mode
        .disableCors
        .build(httpCaches, httpProtocol, throttled, configuration)
    httpRequestDef.build(referrerSession(session))
  }
}

private[gatling] final case class CssResource(uri: Uri, referrer: ResourceReferrer) extends ConcurrentResource {
  override val acceptHeader: Expression[String] = AcceptCssHeaderValueExpression
}

private[gatling] final case class BasicResource(uri: Uri, referrer: ResourceReferrer) extends ConcurrentResource {
  override val acceptHeader: Expression[String] = AcceptAllHeaderValueExpression
}
