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

package io.gatling.http.request.builder

import scala.concurrent.duration.FiniteDuration

import io.gatling.commons.validation._
import io.gatling.core.action.Action
import io.gatling.core.check.{ ChecksumAlgorithm, ChecksumCheck }
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session._
import io.gatling.core.structure.ScenarioContext
import io.gatling.http.{ ResponseBiTransformer, ResponseTransformer }
import io.gatling.http.action.{ HttpActionBuilder, HttpRequestAction }
import io.gatling.http.cache.HttpCaches
import io.gatling.http.check.HttpCheck
import io.gatling.http.check.HttpCheckScope._
import io.gatling.http.check.body.HttpBodyPartialJson
import io.gatling.http.client.uri.Uri
import io.gatling.http.cors.Credentials
import io.gatling.http.engine.response.HttpTracing
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.request._
import io.gatling.http.response.Response
import io.gatling.internal.quicklens._

import io.netty.handler.codec.http.HttpMethod

object HttpAttributes {
  val Empty: HttpAttributes =
    new HttpAttributes(
      checks = Nil,
      postChecks = Nil,
      ignoreProtocolChecks = false,
      silent = None,
      followRedirect = None,
      responseTransformer = None,
      explicitResources = Nil,
      requestTimeout = None,
      credentials = None,
      disableCors = false
    )
}

final case class HttpAttributes(
    checks: List[HttpCheck],
    postChecks: List[Expression[Session]],
    ignoreProtocolChecks: Boolean,
    silent: Option[Boolean],
    followRedirect: Option[Boolean],
    responseTransformer: Option[ResponseBiTransformer],
    explicitResources: List[HttpRequestBuilder],
    requestTimeout: Option[FiniteDuration],
    credentials: Option[Credentials],
    disableCors: Boolean
)

object HttpRequestBuilder {
  private val Logger = com.typesafe.scalalogging.Logger(classOf[HttpRequestBuilder])

  def apply(requestName: Expression[String], method: Expression[HttpMethod], urlOrURI: Either[Expression[String], Uri]): HttpRequestBuilder =
    HttpRequestBuilder(
      CommonAttributes(requestName = requestName, method: Expression[HttpMethod], urlOrURI = urlOrURI),
      BodyAttributes.Empty,
      HttpAttributes.Empty
    )
}

/**
 * This class serves as model for all HttpRequestBuilders
 *
 * @param httpAttributes
 *   the base HTTP attributes
 */
final case class HttpRequestBuilder(commonAttributes: CommonAttributes, bodyAttributes: BodyAttributes, httpAttributes: HttpAttributes)
    extends RequestWithBodyBuilder[HttpRequestBuilder]
    with HttpActionBuilder {
  override protected def newInstance(commonAttributes: CommonAttributes): HttpRequestBuilder =
    HttpRequestBuilder(commonAttributes, bodyAttributes, httpAttributes)
  override protected def newInstance(bodyAttributes: BodyAttributes): HttpRequestBuilder = HttpRequestBuilder(commonAttributes, bodyAttributes, httpAttributes)

  def check(checks: HttpCheck*): HttpRequestBuilder = {
    require(!checks.contains(null), "Checks can't contain null elements. Forward reference issue?")
    this.modify(_.httpAttributes.checks)(_ ::: checks.toList)
  }

  def checkIf(condition: Expression[Boolean])(thenChecks: HttpCheck*): HttpRequestBuilder =
    check(thenChecks.map(_.checkIf(condition)): _*)

  def checkIf(condition: (Response, Session) => Validation[Boolean])(thenChecks: HttpCheck*): HttpRequestBuilder =
    check(thenChecks.map(_.checkIf(condition)): _*)

  /**
   * @param postCheck
   *   applied after the checks on the resulting Session, a Failure fails the request with its message
   */
  def postCheck(postCheck: Expression[Session]): HttpRequestBuilder = {
    require(postCheck != null, "postCheck can't be null. Forward reference issue?")
    this.modify(_.httpAttributes.postChecks)(_ ::: List(postCheck))
  }

  def ignoreProtocolChecks: HttpRequestBuilder = this.modify(_.httpAttributes.ignoreProtocolChecks).setTo(true)

  def silent: HttpRequestBuilder = this.modify(_.httpAttributes.silent).setTo(Some(true))

  def notSilent: HttpRequestBuilder = this.modify(_.httpAttributes.silent).setTo(Some(false))

  def disableFollowRedirect: HttpRequestBuilder = this.modify(_.httpAttributes.followRedirect).setTo(Some(false))

  /**
   * Follow redirects for this request even if they're disabled at the protocol level
   */
  def enableFollowRedirect: HttpRequestBuilder = this.modify(_.httpAttributes.followRedirect).setTo(Some(true))

  /**
   * @param responseTransformer
   *   transforms the response before it's handled to the checks pipeline
   */
  def transformResponse(responseTransformer: ResponseTransformer): HttpRequestBuilder = {
    val newResponseTransformer: ResponseBiTransformer = (response, session) => responseTransformer(response, session).map(newResponse => (newResponse, session))
    this.modify(_.httpAttributes.responseTransformer).setTo(Some(newResponseTransformer))
  }

  private[gatling] def transformResponseAndSession(responseTransformer: ResponseBiTransformer): HttpRequestBuilder =
    this.modify(_.httpAttributes.responseTransformer).setTo(Some(responseTransformer))

  def resources(res: HttpRequestBuilder*): HttpRequestBuilder = {
    require(!res.contains(null), "resources can't contain null elements. Forward reference issue?")
    require(!res.exists(_.httpAttributes.explicitResources.nonEmpty), "resources can't have resources themselves")
    this.modify(_.httpAttributes.explicitResources)(_ ::: res.toList)
  }

  def requestTimeout(timeout: FiniteDuration): HttpRequestBuilder =
    this.modify(_.httpAttributes.requestTimeout).setTo(Some(timeout))

  /**
   * Override the protocol's credentials mode for this request, like `fetch(url, {credentials: ...})`. Only applies when CORS is enabled on the protocol.
   */
  def credentials(credentials: Credentials): HttpRequestBuilder =
    this.modify(_.httpAttributes.credentials).setTo(Some(credentials))

  /**
   * Don't apply CORS to this request even though it's enabled on the protocol, typically for navigations such as cross-origin form submissions, that carry an
   * Origin header but aren't CORS requests
   */
  def disableCors: HttpRequestBuilder =
    this.modify(_.httpAttributes.disableCors).setTo(true)

  override def build(ctx: ScenarioContext, next: Action): Action = {
    val httpComponents = lookUpHttpComponents(ctx.protocolComponentsRegistry)
    val httpRequest = build(httpComponents.httpCaches, httpComponents.httpProtocol, ctx.throttled, ctx.coreComponents.configuration)
    new HttpRequestAction(
      httpRequest,
      httpComponents.httpTxExecutor,
      ctx.coreComponents,
      next
    )
  }

  private[http] def build(httpCaches: HttpCaches, httpProtocol: HttpProtocol, throttled: Boolean, configuration: GatlingConfiguration): HttpRequestDef = {
    val (requestExpressionBuilder, requestConfig) = buildExpressionBuilderAndConfig(httpCaches, httpProtocol, throttled, configuration)
    HttpRequestDef(commonAttributes.requestName, requestExpressionBuilder.build, requestConfig)
  }

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private[http] def buildExpressionBuilderAndConfig(
      httpCaches: HttpCaches,
      httpProtocol: HttpProtocol,
      throttled: Boolean,
      configuration: GatlingConfiguration
  ): (HttpRequestExpressionBuilder, HttpRequestConfig) = {
    val requestChecks = httpAttributes.checks

    val requestAndProtocolChecks =
      if (httpAttributes.ignoreProtocolChecks) {
        requestChecks
      } else {
        val protocolChecks = httpProtocol.responsePart.checks
        requestChecks ::: protocolChecks
      }

    val postChecks =
      if (httpAttributes.ignoreProtocolChecks) {
        httpAttributes.postChecks
      } else {
        httpAttributes.postChecks ::: httpProtocol.responsePart.postChecks
      }

    val checks = HttpBodyPartialJson.restrictToSubset(
      if (requestAndProtocolChecks.exists(_.scope == Status)) requestAndProtocolChecks
      else requestAndProtocolChecks ::: List(RequestBuilder.DefaultHttpCheck)
    )

    val sortedChecks = checks.zipWithIndex
      .sortBy { case (check, rank) =>
        (check.scope, rank)
      }
      .map { case (check, _) =>
        check
      }

    val resolvedFollowRedirect = httpAttributes.followRedirect.getOrElse(httpProtocol.responsePart.followRedirect)

    val resolvedResponseTransformer = httpAttributes.responseTransformer.orElse(httpProtocol.responsePart.responseTransformer)

    val resolvedResources = httpAttributes.explicitResources.map(_.build(httpCaches, httpProtocol, throttled, configuration))

    if (httpAttributes.credentials.isDefined && !httpProtocol.requestPart.cors) {
      val requestName = commonAttributes.requestName match {
        case StaticValueExpression(name) => s"Request $name"
        case _                           => "A request"
      }
      HttpRequestBuilder.Logger.warn(
        s"$requestName sets credentials(...), which only applies when CORS is enabled: add enableCors to the HTTP protocol, or remove credentials(...)"
      )
    }

    val requestExpressionBuilder = new HttpRequestExpressionBuilder(commonAttributes, bodyAttributes, httpAttributes, httpCaches, httpProtocol, configuration)

    val checksumAlgorithms: List[ChecksumAlgorithm] =
      sortedChecks
        .map(_.wrapped)
        .collect { case check: ChecksumCheck[_] => check.algorithm }

    val storeBodyParts = HttpTracing.IS_HTTP_DEBUG_ENABLED ||
      // we can't assume anything about if and how the response body will be used,
      // let's force bytes so we don't risk decoding binary content
      resolvedResponseTransformer.isDefined ||
      sortedChecks.exists(_.scope == Body)

    (
      requestExpressionBuilder,
      HttpRequestConfig(
        checks = sortedChecks,
        postChecks = postChecks,
        responseTransformer = resolvedResponseTransformer,
        throttled = throttled,
        silent = httpAttributes.silent,
        followRedirect = resolvedFollowRedirect,
        checksumAlgorithms = checksumAlgorithms,
        storeBodyParts = storeBodyParts,
        defaultCharset = configuration.core.charset,
        explicitResources = resolvedResources,
        cors = requestExpressionBuilder.cors,
        httpProtocol = httpProtocol
      )
    )
  }
}
