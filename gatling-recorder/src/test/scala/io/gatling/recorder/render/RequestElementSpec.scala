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

package io.gatling.recorder.render

import io.gatling.recorder.render.RequestElement.extractCharsetFromContentType

import io.netty.handler.codec.http.{ DefaultHttpHeaders, EmptyHttpHeaders, HttpHeaders }
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class RequestElementSpec extends AnyFlatSpecLike with Matchers {
  "extractCharsetFromContentType" should "extract unwrapped charset from Content-Type" in {
    extractCharsetFromContentType("text/html; charset=utf-8") shouldBe Some("utf-8")
  }

  it should "extract wrapped charset from Content-Type" in {
    extractCharsetFromContentType("text/html; charset=\"utf-8\"") shouldBe Some("utf-8")
  }

  it should "not extract when Content-Type doesn't have a charset attribute" in {
    extractCharsetFromContentType("text/html") shouldBe None
  }

  private val AppOrigin = "https://app.gatling.io"

  private def headers(entries: (String, String)*): HttpHeaders =
    entries.foldLeft(new DefaultHttpHeaders(false): HttpHeaders) { case (acc, (name, value)) => acc.add(name, value) }

  private def request(method: String, requestHeaders: HttpHeaders, responseHeaders: HttpHeaders): RequestElement =
    RequestElement("https://api.gatling.io/data", method, requestHeaders, None, responseHeaders, None, 200, Nil, Nil)

  "isPreflight" should "detect CORS preflights" in {
    request("OPTIONS", headers("Origin" -> AppOrigin, "Access-Control-Request-Method" -> "PUT"), EmptyHttpHeaders.INSTANCE).isPreflight shouldBe true
    request("OPTIONS", headers("Origin" -> AppOrigin), EmptyHttpHeaders.INSTANCE).isPreflight shouldBe false
  }

  "isCrossOriginNonCors" should "rely on Sec-Fetch-Mode when present" in {
    request(
      "POST",
      headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "navigate"),
      headers("Access-Control-Allow-Origin" -> AppOrigin)
    ).isCrossOriginNonCors shouldBe true
    request("POST", headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "cors"), EmptyHttpHeaders.INSTANCE).isCrossOriginNonCors shouldBe false
  }

  it should "otherwise rely on the response's Access-Control-Allow-Origin" in {
    request("POST", headers("Origin" -> AppOrigin), EmptyHttpHeaders.INSTANCE).isCrossOriginNonCors shouldBe true
    request("POST", headers("Origin" -> AppOrigin), headers("Access-Control-Allow-Origin" -> "*")).isCrossOriginNonCors shouldBe false
  }

  it should "ignore same-origin requests" in {
    request("POST", headers("Origin" -> "https://api.gatling.io"), EmptyHttpHeaders.INSTANCE).isCrossOriginNonCors shouldBe false
    request("POST", EmptyHttpHeaders.INSTANCE, EmptyHttpHeaders.INSTANCE).isCrossOriginNonCors shouldBe false
  }

  "isCredentialedCors" should "detect CORS requests sending cookies" in {
    request("GET", headers("Origin" -> AppOrigin, "Cookie" -> "sid=1"), headers("Access-Control-Allow-Origin" -> AppOrigin)).isCredentialedCors shouldBe true
    request("GET", headers("Origin" -> AppOrigin), headers("Access-Control-Allow-Origin" -> "*")).isCredentialedCors shouldBe false
  }

  it should "detect CORS requests granted credentials and receiving cookies" in {
    request(
      "POST",
      headers("Origin" -> AppOrigin),
      headers("Access-Control-Allow-Origin" -> AppOrigin, "Access-Control-Allow-Credentials" -> "true", "Set-Cookie" -> "sid=1")
    ).isCredentialedCors shouldBe true
    request(
      "POST",
      headers("Origin" -> AppOrigin),
      headers("Access-Control-Allow-Origin" -> AppOrigin, "Set-Cookie" -> "sid=1")
    ).isCredentialedCors shouldBe false
  }

  it should "ignore navigations" in {
    request(
      "POST",
      headers("Origin" -> AppOrigin, "Cookie" -> "sid=1", "Sec-Fetch-Mode" -> "navigate"),
      EmptyHttpHeaders.INSTANCE
    ).isCredentialedCors shouldBe false
  }

  "isCorsRequest" should "detect cross-origin requests sent in CORS mode" in {
    request("GET", headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "cors"), EmptyHttpHeaders.INSTANCE).isCorsRequest shouldBe true
    request("GET", headers("Origin" -> AppOrigin), headers("Access-Control-Allow-Origin" -> "*")).isCorsRequest shouldBe true
    request("POST", headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "navigate"), EmptyHttpHeaders.INSTANCE).isCorsRequest shouldBe false
    request("GET", headers("Origin" -> "https://api.gatling.io", "Sec-Fetch-Mode" -> "cors"), EmptyHttpHeaders.INSTANCE).isCorsRequest shouldBe false
    request("OPTIONS", headers("Origin" -> AppOrigin, "Access-Control-Request-Method" -> "PUT"), EmptyHttpHeaders.INSTANCE).isCorsRequest shouldBe false
  }

  private val preflight = request("OPTIONS", headers("Origin" -> AppOrigin, "Access-Control-Request-Method" -> "PUT"), EmptyHttpHeaders.INSTANCE)
  private val put = request("PUT", headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "cors"), EmptyHttpHeaders.INSTANCE)
  private val navigation = request("POST", headers("Origin" -> AppOrigin, "Sec-Fetch-Mode" -> "navigate"), EmptyHttpHeaders.INSTANCE)

  "HttpTrafficConverter.withCors" should "drop preflights, including resources ones" in {
    val page = request("GET", EmptyHttpHeaders.INSTANCE, EmptyHttpHeaders.INSTANCE).copy(nonEmbeddedResources = List(preflight, put))

    val (elements, cors) = HttpTrafficConverter.withCors(List(preflight, put, TagElement("tag"), page), corsSupported = true)

    cors shouldBe true
    elements shouldBe List(put, TagElement("tag"), page.copy(nonEmbeddedResources = List(put)))
  }

  it should "enable CORS for CORS requests without recorded preflights" in {
    HttpTrafficConverter.withCors(List(put), corsSupported = true) shouldBe ((List(put), true))
    val page = request("GET", EmptyHttpHeaders.INSTANCE, EmptyHttpHeaders.INSTANCE).copy(nonEmbeddedResources = List(put))
    HttpTrafficConverter.withCors(List(page), corsSupported = true) shouldBe ((List(page), true))
  }

  it should "not enable CORS without CORS traffic" in {
    HttpTrafficConverter.withCors(List(navigation), corsSupported = true) shouldBe ((List(navigation), false))
  }

  it should "keep preflights when the format doesn't support CORS" in {
    HttpTrafficConverter.withCors(List(preflight, put), corsSupported = false) shouldBe ((List(preflight, put), false))
  }
}
