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

package io.gatling.http.cors

import java.nio.charset.StandardCharsets.UTF_8
import java.util.Locale

import scala.jdk.CollectionConverters._

import io.gatling.http.client.{ Request, RequestBuilder }
import io.gatling.http.client.realm.BasicRealm
import io.gatling.http.client.resolver.InetAddressNameResolver
import io.gatling.http.client.uri.Uri

import io.netty.handler.codec.http.{ DefaultHttpHeaders, HttpHeaderNames, HttpHeaders, HttpMethod }
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

// expectations come from real Chrome probes, see the CORS design notes
class CorsSpec extends AnyFlatSpecLike with Matchers {
  private val AppOrigin = "https://app.example.test"
  private val ApiUri = Uri.create("https://api.example.test/api/foo?bar=1")

  private def headers(entries: (String, String)*): HttpHeaders =
    entries.foldLeft(new DefaultHttpHeaders(false): HttpHeaders) { case (acc, (name, value)) => acc.add(name, value) }

  private def unsafeNames(entries: (String, String)*): List[String] =
    Cors.corsUnsafeRequestHeaderNames(headers(entries: _*), realm = false)

  "corsUnsafeRequestHeaderNames" should "be lower case, sorted and deduplicated" in {
    unsafeNames(
      "X-Custom-B" -> "1",
      "Authorization" -> "Bearer x",
      "X-Custom-A" -> "2",
      "x-custom-a" -> "3",
      "Content-Type" -> "application/json"
    ) shouldBe List("authorization", "content-type", "x-custom-a", "x-custom-b")
  }

  it should "ignore the headers browsers set themselves" in {
    unsafeNames(
      "Host" -> "api.example.test",
      "Connection" -> "keep-alive",
      "User-Agent" -> "Mozilla/5.0",
      "Accept-Encoding" -> "gzip, deflate, br, zstd",
      "Cookie" -> "sid=1",
      "Origin" -> AppOrigin,
      "Referer" -> s"$AppOrigin/",
      "DNT" -> "1",
      "sec-ch-ua" -> "\"Chromium\";v=\"158\"",
      "sec-ch-ua-mobile" -> "?0",
      "Sec-Fetch-Site" -> "same-site",
      "Sec-Fetch-Mode" -> "cors",
      "Sec-Fetch-Dest" -> "empty",
      "Proxy-Authorization" -> "Basic xxx",
      "Upgrade-Insecure-Requests" -> "1",
      "Priority" -> "u=1, i"
    ) shouldBe empty
  }

  it should "count Cache-Control and Pragma as author headers" in {
    unsafeNames("Cache-Control" -> "no-cache", "Pragma" -> "no-cache") shouldBe List("cache-control", "pragma")
  }

  it should "accept the safelisted Content-Types, with parameters" in {
    unsafeNames("Content-Type" -> "text/plain;charset=UTF-8") shouldBe empty
    unsafeNames("Content-Type" -> "application/x-www-form-urlencoded") shouldBe empty
    unsafeNames("Content-Type" -> "multipart/form-data; boundary=xyz") shouldBe empty
    unsafeNames("Content-Type" -> "application/json") shouldBe List("content-type")
  }

  it should "apply the safelisted header value rules" in {
    unsafeNames("Accept" -> "application/json, text/plain, */*") shouldBe empty
    unsafeNames("Accept" -> "a(b)") shouldBe List("accept")
    unsafeNames("Accept" -> ("a" * 129)) shouldBe List("accept")
    unsafeNames("Accept-Language" -> "en-US,en;q=0.9") shouldBe empty
    unsafeNames("Accept-Language" -> "en_US") shouldBe List("accept-language")
    unsafeNames("Range" -> "bytes=0-99") shouldBe empty
    unsafeNames("Range" -> "bytes=100-") shouldBe empty
    unsafeNames("Range" -> "bytes=-500") shouldBe List("range")
    unsafeNames("Range" -> "bytes=99-0") shouldBe List("range")
  }

  it should "make all safelisted headers unsafe when their values exceed 1024 bytes in total" in {
    unsafeNames((1 to 9).map(i => "Accept" -> s"$i${"a" * 120}"): _*) shouldBe List("accept")
  }

  it should "ignore Authorization when it comes from a realm" in {
    Cors.corsUnsafeRequestHeaderNames(headers("Authorization" -> "Basic xxx"), realm = true) shouldBe empty
  }

  "crossOrigin" should "detect cross-origin requests" in {
    Cors.crossOrigin(headers("Origin" -> AppOrigin), ApiUri) shouldBe Some(AppOrigin)
    Cors.crossOrigin(headers("Origin" -> "https://api.example.test"), ApiUri) shouldBe None
    Cors.crossOrigin(headers("Origin" -> "https://api.example.test:443"), ApiUri) shouldBe None
    Cors.crossOrigin(headers("Origin" -> "http://api.example.test"), ApiUri) shouldBe Some("http://api.example.test")
    Cors.crossOrigin(headers("Origin" -> "https://api.example.test:8443"), ApiUri) shouldBe Some("https://api.example.test:8443")
    Cors.crossOrigin(headers("Origin" -> "null"), ApiUri) shouldBe Some("null")
    Cors.crossOrigin(headers(), ApiUri) shouldBe None
  }

  it should "never consider hand-written preflights as CORS requests" in {
    Cors.crossOrigin(headers("Origin" -> AppOrigin, "Access-Control-Request-Method" -> "PUT"), ApiUri) shouldBe None
  }

  "includeCredentials" should "follow the credentials mode" in {
    val cross = headers("Origin" -> AppOrigin)
    val same = headers("Origin" -> "https://api.example.test")
    Cors.includeCredentials(Credentials.Include, cross, ApiUri) shouldBe true
    Cors.includeCredentials(Credentials.SameOrigin, cross, ApiUri) shouldBe false
    Cors.includeCredentials(Credentials.SameOrigin, same, ApiUri) shouldBe true
    Cors.includeCredentials(Credentials.Omit, same, ApiUri) shouldBe false
    Cors.includeCredentials(Credentials.Omit, cross, ApiUri) shouldBe false
  }

  it should "never include credentials in hand-written preflights" in {
    val preflight = headers("Origin" -> AppOrigin, "Access-Control-Request-Method" -> "PUT")
    Cors.includeCredentials(Credentials.Include, preflight, ApiUri) shouldBe false
    Cors.includeCredentials(Credentials.SameOrigin, preflight, ApiUri) shouldBe false
    Cors.includeCredentials(Credentials.Omit, preflight, ApiUri) shouldBe false
  }

  private def check(include: Boolean, entries: (String, String)*): Option[String] =
    Cors.checkResponse(headers(entries: _*), AppOrigin, include)

  "checkResponse" should "pass when the origin is allowed" in {
    check(include = false, "Access-Control-Allow-Origin" -> "*") shouldBe None
    check(include = false, "Access-Control-Allow-Origin" -> AppOrigin) shouldBe None
    check(include = true, "Access-Control-Allow-Origin" -> AppOrigin, "Access-Control-Allow-Credentials" -> "true") shouldBe None
  }

  // probes act-no-acao-*, act-star-include, act-no-acac-include, act-acac-TRUE-include
  it should "fail like Chrome" in {
    check(include = true) shouldBe defined
    check(include = false) shouldBe defined
    check(include = true, "Access-Control-Allow-Origin" -> "*", "Access-Control-Allow-Credentials" -> "true") shouldBe defined
    check(include = true, "Access-Control-Allow-Origin" -> AppOrigin) shouldBe defined
    check(include = true, "Access-Control-Allow-Origin" -> AppOrigin, "Access-Control-Allow-Credentials" -> "TRUE") shouldBe defined
    check(include = false, "Access-Control-Allow-Origin" -> "https://other.example.test") shouldBe defined
    check(include = false, "Access-Control-Allow-Origin" -> AppOrigin, "Access-Control-Allow-Origin" -> AppOrigin) shouldBe defined
  }

  // probes redir-cross, redir-cross-target-echo
  it should "only accept null or * after a cross-origin redirect" in {
    Cors.checkResponse(headers("Access-Control-Allow-Origin" -> "*"), Cors.NullOrigin, include = false) shouldBe None
    Cors.checkResponse(headers("Access-Control-Allow-Origin" -> "null"), Cors.NullOrigin, include = false) shouldBe None
    Cors.checkResponse(headers("Access-Control-Allow-Origin" -> AppOrigin), Cors.NullOrigin, include = false) shouldBe defined
  }

  private val Now = 1000000L

  @SuppressWarnings(Array("org.wartremover.warts.DefaultArguments"))
  private def preflight(
      include: Boolean,
      method: String = "PUT",
      unsafeHeaderNames: List[String] = List("x-custom-a"),
      status: Int = 204,
      acao: String = AppOrigin,
      extra: Seq[(String, String)] = Seq(
        "Access-Control-Allow-Credentials" -> "true",
        "Access-Control-Allow-Methods" -> "PUT, DELETE",
        "Access-Control-Allow-Headers" -> "authorization, content-type, x-custom-a, x-custom-b, x-other"
      )
  ): Either[String, CorsPreflightResult] =
    Cors.checkPreflightResponse(status, headers(("Access-Control-Allow-Origin" -> acao) +: extra: _*), AppOrigin, include, method, unsafeHeaderNames, Now)

  private def allowing(methods: String, headerNames: String, others: (String, String)*): Seq[(String, String)] =
    Seq("Access-Control-Allow-Methods" -> methods, "Access-Control-Allow-Headers" -> headerNames) ++ others

  "checkPreflightResponse" should "accept any 2xx status" in {
    preflight(include = true, status = 204) shouldBe a[Right[_, _]]
    preflight(include = true, status = 200) shouldBe a[Right[_, _]]
  }

  // probes pf-404, pf-302
  it should "reject other statuses" in {
    preflight(include = true, status = 404) shouldBe a[Left[_, _]]
    preflight(include = true, status = 302) shouldBe a[Left[_, _]]
  }

  // probes pf-star-*
  it should "only accept wildcards without credentials" in {
    preflight(include = true, acao = "*") shouldBe a[Left[_, _]]
    preflight(include = true, extra = allowing("*", "x-custom-a", "Access-Control-Allow-Credentials" -> "true")) shouldBe a[Left[_, _]]
    preflight(include = false, acao = "*", extra = allowing("*", "x-custom-a")) shouldBe a[Right[_, _]]
    preflight(include = false, acao = "*", extra = allowing("PUT", "*")) shouldBe a[Right[_, _]]
    preflight(include = true, extra = allowing("PUT", "*", "Access-Control-Allow-Credentials" -> "true")) shouldBe a[Left[_, _]]
  }

  // probe pf-star-headers-authz: Chrome deviates from the Fetch spec
  it should "let the headers wildcard cover Authorization" in {
    preflight(include = false, acao = "*", unsafeHeaderNames = List("authorization"), extra = allowing("PUT", "*")) shouldBe a[Right[_, _]]
  }

  // probes pf-method-lowercase, pf-header-uppercase
  it should "compare methods case-sensitively and header names case-insensitively" in {
    preflight(include = false, extra = allowing("put", "x-custom-a")) shouldBe a[Left[_, _]]
    preflight(include = false, extra = allowing("PUT", "X-CUSTOM-A")) shouldBe a[Right[_, _]]
  }

  // probe pf-no-acac-include
  it should "require Access-Control-Allow-Credentials with credentials" in {
    preflight(include = true, extra = allowing("PUT", "x-custom-a")) shouldBe a[Left[_, _]]
  }

  it should "not require the safelisted methods to be listed" in {
    preflight(include = false, method = "POST", extra = allowing("", "x-custom-a")) shouldBe a[Right[_, _]]
  }

  it should "reject headers and methods that aren't listed" in {
    preflight(include = false, method = "PATCH") shouldBe a[Left[_, _]]
    preflight(include = false, unsafeHeaderNames = List("x-new")) shouldBe a[Left[_, _]]
  }

  it should "reject invalid allow lists" in {
    preflight(include = false, extra = allowing("PUT, DE LETE", "x-custom-a")) shouldBe a[Left[_, _]]
    preflight(include = false, extra = allowing("PUT", "x-custom-a, x:b")) shouldBe a[Left[_, _]]
  }

  it should "ignore empty allow list elements" in {
    preflight(include = false, extra = allowing("PUT,,", " , x-custom-a ,")) shouldBe a[Right[_, _]]
  }

  private def expires(maxAge: Option[String]): Long =
    preflight(include = false, extra = allowing("PUT", "x-custom-a") ++ maxAge.map("Access-Control-Max-Age" -> _)).map(_.expires).getOrElse(-1L)

  it should "compute the max age like Chrome" in {
    expires(None) shouldBe Now + 5000
    expires(Some("foo")) shouldBe Now + 5000
    expires(Some("600")) shouldBe Now + 600000
    expires(Some("-1")) shouldBe Now
    expires(Some("86400")) shouldBe Now + 7200000
  }

  private val cachedResult = CorsPreflightResult(credentialed = false, Set("PUT", "DELETE"), Set("x-custom-a", "x-other"), expires = Now + 600000)

  // probes cache-max, cache-cred, cache-cred-rev, cache-default
  "CorsPreflightResult" should "stand for the preflight of any request it allows, like Chrome's cache" in {
    cachedResult.allows("PUT", List("x-custom-a"), include = false, Now) shouldBe true
    cachedResult.allows("DELETE", List("x-custom-a"), include = false, Now) shouldBe true
    cachedResult.allows("PUT", List("x-other"), include = false, Now) shouldBe true
    cachedResult.allows("PUT", List("x-new"), include = false, Now) shouldBe false
    cachedResult.allows("PATCH", Nil, include = false, Now) shouldBe false
    cachedResult.allows("PUT", List("x-custom-a"), include = true, Now) shouldBe false
    cachedResult.copy(credentialed = true).allows("PUT", List("x-custom-a"), include = false, Now) shouldBe true
    cachedResult.allows("PUT", List("x-custom-a"), include = false, Now + 600000) shouldBe false
  }

  private def actualRequest(extraHeaders: (String, String)*): Request = {
    val requestHeaders = headers(
      Seq(
        "Origin" -> AppOrigin,
        "User-Agent" -> "Mozilla/5.0",
        "Referer" -> s"$AppOrigin/",
        "Accept-Encoding" -> "gzip, deflate",
        "Accept-Language" -> "en-US",
        "Authorization" -> "Bearer x",
        "X-Custom-A" -> "1",
        "Content-Type" -> "application/json"
      ) ++ extraHeaders: _*
    )
    new RequestBuilder("actual", HttpMethod.PUT, ApiUri, InetAddressNameResolver.JAVA_RESOLVER)
      .setHeaders(requestHeaders)
      .setRealm(new BasicRealm("user", "pass"))
      .setDefaultCharset(UTF_8)
      .build
  }

  // probe pf-basic
  "preflightRequest" should "send Chrome's headers in Chrome's order, without credentials" in {
    val actual = actualRequest("Cookie" -> "sid=1")
    val unsafe = List("authorization", "content-type", "x-custom-a")
    val preflightRequest = Cors.preflightRequest(actual, AppOrigin, unsafe, UTF_8)

    preflightRequest.getName shouldBe "actual Preflight"
    preflightRequest.getMethod shouldBe HttpMethod.OPTIONS
    preflightRequest.getUri shouldBe ApiUri
    preflightRequest.getRealm shouldBe null
    preflightRequest.getBody shouldBe null
    preflightRequest.getHeaders.names.asScala.toList.map(_.toLowerCase(Locale.ROOT)) shouldBe List(
      "host",
      "accept",
      "access-control-request-method",
      "access-control-request-headers",
      "origin",
      "user-agent",
      "referer",
      "accept-encoding",
      "accept-language"
    )
    preflightRequest.getHeaders.get(HttpHeaderNames.ACCEPT) shouldBe "*/*"
    preflightRequest.getHeaders.get(HttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD) shouldBe "PUT"
    preflightRequest.getHeaders.get(HttpHeaderNames.ACCESS_CONTROL_REQUEST_HEADERS) shouldBe "authorization,content-type,x-custom-a"
  }

  // probe pf-noheaders
  it should "omit Access-Control-Request-Headers when there's no unsafe header" in {
    Cors.preflightRequest(actualRequest(), AppOrigin, Nil, UTF_8).getHeaders.contains(HttpHeaderNames.ACCESS_CONTROL_REQUEST_HEADERS) shouldBe false
  }

  it should "only add Sec-Fetch headers when the actual request has some" in {
    Cors.preflightRequest(actualRequest(), AppOrigin, Nil, UTF_8).getHeaders.names.asScala.exists(_.startsWith("Sec-Fetch")) shouldBe false

    val withSecFetch = Cors.preflightRequest(actualRequest("Sec-Fetch-Site" -> "same-site", "Sec-Fetch-Mode" -> "cors"), AppOrigin, Nil, UTF_8).getHeaders
    withSecFetch.get("Sec-Fetch-Mode") shouldBe "cors"
    withSecFetch.get("Sec-Fetch-Site") shouldBe "same-site"
    withSecFetch.get("Sec-Fetch-Dest") shouldBe "empty"
  }
}
