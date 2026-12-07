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

import java.nio.charset.StandardCharsets.UTF_8
import java.util.function.{ Function => JFunction }

import scala.jdk.CollectionConverters._

import io.gatling.core.EmptySession
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session.Session
import io.gatling.http.cache.Http2PriorKnowledgeSupport
import io.gatling.http.client.{ Http2FlowControlWindows, Http2PriorKnowledge, Request, RequestBuilder }
import io.gatling.http.client.body.string.StringRequestBodyBuilder
import io.gatling.http.client.proxy.HttpProxyServer
import io.gatling.http.client.realm.{ BasicRealm, DigestRealm }
import io.gatling.http.client.referrer.{ Referrer, ReferrerPolicy }
import io.gatling.http.client.uri.Uri
import io.gatling.http.cookie.CookieSupport
import io.gatling.http.protocol.{ HttpProtocol, HttpProtocolBuilder }

import io.netty.handler.codec.http.{ DefaultHttpHeaders, EmptyHttpHeaders, HttpHeaderNames, HttpHeaderValues, HttpHeaders, HttpMethod, HttpResponseStatus }
import io.netty.handler.codec.http.cookie.DefaultCookie
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class FollowUpProcessorSpec extends AnyFlatSpecLike with Matchers with EmptySession {
  private val configuration = GatlingConfiguration.loadForTest()

  private val httpProtocol: HttpProtocol =
    HttpProtocolBuilder(configuration).enableHttp2
      .http2PriorKnowledge(Map("other.gatling.io" -> true))
      .build

  private val session = Http2PriorKnowledgeSupport.setHttp2PriorKnowledge(httpProtocol)(emptySession)

  private val windows = new Http2FlowControlWindows(1024 * 1024, 10 * 1024 * 1024)
  private val signatureCalculator: JFunction[Request, Request] = request => request
  private val proxy = new HttpProxyServer("localhost", 8080, null, false, EmptyHttpHeaders.INSTANCE)

  private def originalRequest(): Request =
    new RequestBuilder("original", HttpMethod.POST, Uri.create("https://gatling.io/foo"), null)
      .setHeaders(
        new DefaultHttpHeaders()
          .add("X-Custom", "foo")
          .add(HttpHeaderNames.COOKIE, "user=cookie")
          .add(HttpHeaderNames.EXPECT, HttpHeaderValues.CONTINUE)
      )
      .setBodyBuilder(new StringRequestBodyBuilder("Hello World"))
      .setAutoOrigin(true)
      .setSignatureCalculator(signatureCalculator)
      .setProxyServer(proxy)
      .setHttp2Enabled(true)
      .setHttp2FlowControlWindows(windows)
      .build

  private def keepsOriginalSettings(followUp: Request): Unit = {
    followUp.isAutoOrigin shouldBe true
    followUp.getSignatureCalculator shouldBe theSameInstanceAs(signatureCalculator)
    followUp.getProxyServer shouldBe theSameInstanceAs(proxy)
    followUp.isHttp2Enabled shouldBe true
    followUp.getHttp2FlowControlWindows shouldBe windows
    followUp.getHeaders.get("X-Custom") shouldBe "foo"
  }

  private def keepsOriginalRequestUnchanged(original: Request, originalHeaders: Map[String, String]): Unit =
    withClue("the original request must not be altered: ") {
      headersOf(original) shouldBe originalHeaders
    }

  private def headersOf(request: Request): Map[String, String] = {
    val headers = request.getHeaders.entries.iterator
    Iterator.continually(headers).takeWhile(_.hasNext).map(_.next()).map(e => e.getKey -> e.getValue).toMap
  }

  "redirectRequest" should "keep the original request's settings and use the redirect remote's prior knowledge" in {
    val original = originalRequest()
    val originalHeaders = headersOf(original)

    val redirect = FollowUpProcessor.redirectRequest(
      "original",
      original,
      session,
      HttpResponseStatus.TEMPORARY_REDIRECT,
      EmptyHttpHeaders.INSTANCE,
      httpProtocol,
      Uri.create("https://other.gatling.io/bar"),
      UTF_8,
      1,
      None
    )

    keepsOriginalSettings(redirect)
    redirect.getHeaders.contains(HttpHeaderNames.COOKIE) shouldBe false
    redirect.getHttp2PriorKnowledge shouldBe Http2PriorKnowledge.HTTP2_SUPPORTED
    redirect.getHeaders.get(HttpHeaderNames.HOST) shouldBe "other.gatling.io"
    keepsOriginalRequestUnchanged(original, originalHeaders)
  }

  private def redirectWithCredentials(original: Request, redirectUri: String): Request =
    FollowUpProcessor.redirectRequest(
      "original",
      original,
      session,
      HttpResponseStatus.FOUND,
      EmptyHttpHeaders.INSTANCE,
      httpProtocol,
      Uri.create(redirectUri),
      UTF_8,
      1,
      None
    )

  private def requestWithAuthorizationHeader(): Request =
    new RequestBuilder("original", HttpMethod.GET, Uri.create("https://gatling.io/foo"), null)
      .setHeaders(new DefaultHttpHeaders().add(HttpHeaderNames.AUTHORIZATION, "Bearer secret"))
      .build

  private def requestWithRealm(): Request =
    new RequestBuilder("original", HttpMethod.GET, Uri.create("https://gatling.io/foo"), null)
      .setRealm(new BasicRealm("user", "password"))
      .build

  it should "keep the Authorization header and the realm on a same-origin redirect" in {
    redirectWithCredentials(requestWithAuthorizationHeader(), "https://gatling.io/bar").getHeaders.get(HttpHeaderNames.AUTHORIZATION) shouldBe "Bearer secret"
    redirectWithCredentials(requestWithRealm(), "https://gatling.io/bar").getRealm shouldBe a[BasicRealm]
  }

  it should "drop the Authorization header and the realm on a cross-origin redirect, like the Fetch spec and Chrome" in {
    for (redirectUri <- List("https://other.gatling.io/bar", "http://gatling.io/bar", "https://gatling.io:8443/bar")) {
      withClue(s"redirect to $redirectUri: ") {
        val original = requestWithAuthorizationHeader()
        redirectWithCredentials(original, redirectUri).getHeaders.contains(HttpHeaderNames.AUTHORIZATION) shouldBe false
        original.getHeaders.get(HttpHeaderNames.AUTHORIZATION) shouldBe "Bearer secret"
        redirectWithCredentials(requestWithRealm(), redirectUri).getRealm shouldBe null
      }
    }
  }

  private def requestWithReferrer(): Request =
    new RequestBuilder("original", HttpMethod.POST, Uri.create("https://gatling.io/foo"), null)
      .setAutoOrigin(true)
      .setReferrer(Referrer.forDocument(Uri.create("https://gatling.io/page?q=1"), ReferrerPolicy.DEFAULT))
      .build

  private def redirectWithReferrer(original: Request, redirectUri: String, responseHeaders: HttpHeaders): Request =
    FollowUpProcessor.redirectRequest(
      "original",
      original,
      session,
      HttpResponseStatus.TEMPORARY_REDIRECT,
      responseHeaders,
      httpProtocol,
      Uri.create(redirectUri),
      UTF_8,
      1,
      None
    )

  it should "recompute the Referer and null the Origin on a cross-origin redirect, like Chrome" in {
    val original = requestWithReferrer()
    original.getHeaders.get(HttpHeaderNames.REFERER) shouldBe "https://gatling.io/page?q=1"
    original.getHeaders.get(HttpHeaderNames.ORIGIN) shouldBe "https://gatling.io"

    val redirect = redirectWithReferrer(original, "https://other.gatling.io/bar", EmptyHttpHeaders.INSTANCE)
    redirect.getHeaders.get(HttpHeaderNames.REFERER) shouldBe "https://gatling.io/"
    redirect.getHeaders.get(HttpHeaderNames.ORIGIN) shouldBe "null"
  }

  it should "apply the redirect response's Referrer-Policy to the Referer but not to the Origin, like Chrome" in {
    val redirect =
      redirectWithReferrer(requestWithReferrer(), "https://gatling.io/bar", new DefaultHttpHeaders().add(ReferrerPolicy.REFERRER_POLICY, "no-referrer"))
    redirect.getHeaders.contains(HttpHeaderNames.REFERER) shouldBe false
    redirect.getHeaders.get(HttpHeaderNames.ORIGIN) shouldBe "https://gatling.io"
  }

  private def requestWithCookieHeader(session: Session): Request =
    new RequestBuilder("original", HttpMethod.GET, Uri.create("https://gatling.io/foo"), null)
      .setHeaders(new DefaultHttpHeaders().add(HttpHeaderNames.COOKIE, "user=cookie; overridden=user"))
      .setCookies(CookieSupport.getStoredCookies(session, Uri.create("https://gatling.io/foo")).asJava)
      .build

  private def sessionWithStoredCookies: Session =
    List("gatling.io", "other.gatling.io").foldLeft(session) { (session, domain) =>
      List(new DefaultCookie("stored", domain), new DefaultCookie("overridden", "stored")).foldLeft(session) { (session, cookie) =>
        CookieSupport.storeCookie(session, domain, "/", cookie, System.currentTimeMillis())
      }
    }

  it should "keep the Cookie header the user set, merged with the stored cookies, on a same-origin redirect" in {
    val cookieSession = sessionWithStoredCookies
    val original = requestWithCookieHeader(cookieSession)
    original.getHeaders.get(HttpHeaderNames.COOKIE) shouldBe "user=cookie; overridden=user; stored=gatling.io"

    val redirect = FollowUpProcessor.redirectRequest(
      "original",
      original,
      cookieSession,
      HttpResponseStatus.FOUND,
      EmptyHttpHeaders.INSTANCE,
      httpProtocol,
      Uri.create("https://gatling.io/bar"),
      UTF_8,
      1,
      None
    )

    redirect.getHeaders.getAll(HttpHeaderNames.COOKIE).asScala shouldBe List("user=cookie; overridden=user; stored=gatling.io")
  }

  it should "drop the Cookie header the user set but send the stored cookies on a cross-origin redirect" in {
    val cookieSession = sessionWithStoredCookies

    for (redirectUri <- List("https://other.gatling.io/bar", "http://gatling.io/bar", "https://gatling.io:8443/bar")) {
      val redirect = FollowUpProcessor.redirectRequest(
        "original",
        requestWithCookieHeader(cookieSession),
        cookieSession,
        HttpResponseStatus.FOUND,
        EmptyHttpHeaders.INSTANCE,
        httpProtocol,
        Uri.create(redirectUri),
        UTF_8,
        1,
        None
      )

      withClue(redirectUri) {
        Option(redirect.getHeaders.get(HttpHeaderNames.COOKIE)) shouldBe CookieSupport
          .getStoredCookies(cookieSession, Uri.create(redirectUri))
          .map(cookie => s"${cookie.name}=${cookie.value}")
          .reduceOption(_ + "; " + _)
      }
    }
  }

  "digestChallengeRequest" should "keep the original request's settings, including the proxy" in {
    val original = originalRequest()
    val originalHeaders = headersOf(original)

    val challenge = FollowUpProcessor.digestChallengeRequest("original", original, session, httpProtocol, new DigestRealm("user", "password"), UTF_8, None)

    keepsOriginalSettings(challenge)
    challenge.getHeaders.get(HttpHeaderNames.COOKIE) shouldBe "user=cookie"
    challenge.getHttp2PriorKnowledge shouldBe null
    keepsOriginalRequestUnchanged(original, originalHeaders)
  }

  "expectationFailedRequest" should "keep the original request's settings without the expectation" in {
    val original = originalRequest()
    val originalHeaders = headersOf(original)

    val retry = FollowUpProcessor.expectationFailedRequest(original, session, httpProtocol, UTF_8, None)

    keepsOriginalSettings(retry)
    retry.getHeaders.get(HttpHeaderNames.COOKIE) shouldBe "user=cookie"
    retry.getName shouldBe "original Retry Without Expect"
    retry.getHeaders.contains(HttpHeaderNames.EXPECT) shouldBe false
    keepsOriginalRequestUnchanged(original, originalHeaders)
  }
}
