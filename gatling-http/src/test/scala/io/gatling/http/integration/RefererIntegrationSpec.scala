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

package io.gatling.http.integration

import java.nio.charset.StandardCharsets.UTF_8

import io.gatling.core.CoreDsl
import io.gatling.core.config.GatlingConfiguration
import io.gatling.http.{ HttpDsl, HttpSpec }

import io.netty.buffer.Unpooled
import io.netty.channel.ChannelFutureListener
import io.netty.handler.codec.http.{
  DefaultFullHttpResponse,
  FullHttpRequest,
  HttpHeaderNames => NettyHttpHeaderNames,
  HttpMethod,
  HttpResponseStatus,
  HttpVersion
}

class RefererIntegrationSpec extends HttpSpec with CoreDsl with HttpDsl {
  override implicit val configuration: GatlingConfiguration = GatlingConfiguration.loadForTest()

  // localhost is the base URL, 127.0.0.1 another origin on the same server
  private val PageOrigin = s"http://localhost:$mockHttpPort"
  private val PageUrl = s"$PageOrigin/page?q=1"
  private val CrossOrigin = s"http://127.0.0.1:$mockHttpPort"

  private def respond(status: HttpResponseStatus, headers: (CharSequence, String)*): ChannelProcessor =
    respondWithBody(status, "", headers: _*)

  private def respondWithBody(status: HttpResponseStatus, body: String, headers: (CharSequence, String)*): ChannelProcessor = ctx => {
    val content = Unpooled.copiedBuffer(body, UTF_8)
    val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status, content)
    headers.foreach { case (name, value) => response.headers.add(name, value) }
    response.headers.set(NettyHttpHeaderNames.CONTENT_LENGTH, content.readableBytes)
    ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)
  }

  private def html(body: String, headers: (CharSequence, String)*): ChannelProcessor =
    respondWithBody(HttpResponseStatus.OK, body, (NettyHttpHeaderNames.CONTENT_TYPE -> "text/html") +: headers: _*)

  private def css(body: String, headers: (CharSequence, String)*): ChannelProcessor =
    respondWithBody(HttpResponseStatus.OK, body, (NettyHttpHeaderNames.CONTENT_TYPE -> "text/css") +: headers: _*)

  private def page(referrerPolicy: Option[String]): ChannelProcessor =
    respond(HttpResponseStatus.OK, (NettyHttpHeaderNames.CONTENT_TYPE -> "text/html") :: referrerPolicy.map("Referrer-Policy" -> _).toList: _*)

  private def redirect(status: HttpResponseStatus, location: String, headers: (CharSequence, String)*): ChannelProcessor =
    respond(status, (NettyHttpHeaderNames.LOCATION -> location) +: headers: _*)

  private val ok: ChannelProcessor = respond(HttpResponseStatus.OK)

  private def header(name: CharSequence, value: Option[String])(request: FullHttpRequest): Unit =
    withClue(s"${request.method} ${request.uri} $name: ") {
      Option(request.headers.get(name)) shouldBe value
    }

  private def referer(value: Option[String]): FullHttpRequest => Unit = header(NettyHttpHeaderNames.REFERER, value)
  private def origin(value: Option[String]): FullHttpRequest => Unit = header(NettyHttpHeaderNames.ORIGIN, value)

  private def handler(referrerPolicy: Option[String]): Handler = {
    case HttpRequest(HttpMethod.GET, "/page?q=1")             => page(referrerPolicy)
    case HttpRequest(HttpMethod.POST, "/redirect-307")        => redirect(HttpResponseStatus.TEMPORARY_REDIRECT, s"$CrossOrigin/redirected")
    case HttpRequest(HttpMethod.GET, "/redirect-no-referrer") =>
      redirect(HttpResponseStatus.FOUND, "/redirected-no-referrer", "Referrer-Policy" -> "no-referrer")
    case HttpRequest(HttpMethod.GET, "/permanent")             => redirect(HttpResponseStatus.MOVED_PERMANENTLY, s"$CrossOrigin/permanent-target")
    case HttpRequest(HttpMethod.GET, "/permanent-no-referrer") =>
      redirect(HttpResponseStatus.MOVED_PERMANENTLY, "/permanent-no-referrer-target", "Referrer-Policy" -> "no-referrer")
    case HttpRequest(HttpMethod.GET, "/css-page") =>
      html(
        s"""<style>@import url("$CrossOrigin/inline-imported.css");</style>
           |<link rel="stylesheet" href="$CrossOrigin/style.css">
           |<link rel="stylesheet" href="$CrossOrigin/style-origin.css">""".stripMargin,
        "Referrer-Policy" -> "unsafe-url"
      )
    case HttpRequest(HttpMethod.GET, "/meta-page") =>
      html(
        s"""<head><meta name="referrer" content="no-referrer"></head>
           |<img src="/img-meta">
           |<img src="$CrossOrigin/img-attr" referrerpolicy="unsafe-url">""".stripMargin,
        "Referrer-Policy" -> "unsafe-url"
      )
    case HttpRequest(HttpMethod.GET, "/other-page")    => html("")
    case HttpRequest(HttpMethod.GET, "/cached-page")   => html("", NettyHttpHeaderNames.CACHE_CONTROL -> "max-age=3600")
    case HttpRequest(HttpMethod.GET, "/cached-origin") =>
      html("", NettyHttpHeaderNames.CACHE_CONTROL -> "max-age=3600", "Referrer-Policy" -> "origin")
    case request @ HttpRequest(HttpMethod.GET, "/revalidated-page") if request.headers.contains(NettyHttpHeaderNames.IF_NONE_MATCH) =>
      respond(HttpResponseStatus.NOT_MODIFIED, NettyHttpHeaderNames.ETAG -> "\"v1\"")
    case HttpRequest(HttpMethod.GET, "/revalidated-page") =>
      html("", NettyHttpHeaderNames.CACHE_CONTROL -> "no-cache", NettyHttpHeaderNames.ETAG -> "\"v1\"", "Referrer-Policy" -> "origin")
    case HttpRequest(HttpMethod.GET, "/style.css")        => css(s"""@import url("$PageOrigin/imported.css");""")
    case HttpRequest(HttpMethod.GET, "/style-origin.css") => css(s"""@import url("$PageOrigin/imported-origin.css");""", "Referrer-Policy" -> "origin")
    case _                                                => ok
  }

  "autoReferer" should "send the full URL to the same origin and the origin to another one by default" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("same").post("/same").body(StringBody("x")))
          .exec(http("cross").post(s"$CrossOrigin/cross").body(StringBody("x")))
      ).isFailed shouldBe false

      verifyRequestTo("/page?q=1", 1, referer(None))
      verifyRequestTo("/same", 1, referer(Some(PageUrl)), origin(Some(PageOrigin)))
      verifyRequestTo("/cross", 1, referer(Some(s"$PageOrigin/")), origin(Some(PageOrigin)))
    }
  }

  it should "honor the page's Referrer-Policy header" in {
    runWithHttpServer(handler(Some("unknown, no-referrer"))) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("same").post("/same").body(StringBody("x")))
          .exec(http("get").get("/get"))
      ).isFailed shouldBe false

      verifyRequestTo("/same", 1, referer(None), origin(Some("null")))
      verifyRequestTo("/get", 1, referer(None), origin(None))
    }
  }

  it should "send no Referer to another origin with the same-origin policy" in {
    runWithHttpServer(handler(Some("same-origin"))) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("same").get("/same"))
          .exec(http("cross").post(s"$CrossOrigin/cross").body(StringBody("x")))
      ).isFailed shouldBe false

      verifyRequestTo("/same", 1, referer(Some(PageUrl)))
      verifyRequestTo("/cross", 1, referer(None), origin(Some("null")))
    }
  }

  it should "recompute the Referer and null the Origin on a cross-origin redirect" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("redirect").post("/redirect-307").body(StringBody("x")))
      ).isFailed shouldBe false

      verifyRequestTo("/redirect-307", 1, referer(Some(PageUrl)), origin(Some(PageOrigin)))
      verifyRequestTo("/redirected", 1, referer(Some(s"$PageOrigin/")), origin(Some("null")))
    }
  }

  it should "apply the redirect response's Referrer-Policy header" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("redirect").get("/redirect-no-referrer"))
      ).isFailed shouldBe false

      verifyRequestTo("/redirect-no-referrer", 1, referer(Some(PageUrl)))
      verifyRequestTo("/redirected-no-referrer", 1, referer(None))
    }
  }

  it should "recompute the Referer on a cached permanent redirect" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("permanent1").get("/permanent"))
          .exec(http("permanent2").get("/permanent"))
      ).isFailed shouldBe false

      // the second request goes straight to the cached target
      verifyRequestTo("/permanent", 1, referer(Some(PageUrl)))
      verifyRequestTo("/permanent-target", 2, referer(Some(s"$PageOrigin/")))
    }
  }

  it should "apply the cached permanent redirect response's Referrer-Policy header, like Chrome" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("permanent1").get("/permanent-no-referrer"))
          .exec(http("permanent2").get("/permanent-no-referrer"))
      ).isFailed shouldBe false

      verifyRequestTo("/permanent-no-referrer", 1, referer(Some(PageUrl)))
      verifyRequestTo("/permanent-no-referrer-target", 2, referer(None))
    }
  }

  it should "send the importing stylesheet's URL with its policy, or else the page's one, with an @import, like Chrome" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer").exec(http("page").get("/css-page")),
        protocolCustomizer = _.inferHtmlResources()
      ).isFailed shouldBe false

      verifyRequestTo("/style.css", 1, referer(Some(s"$PageOrigin/css-page")))
      verifyRequestTo("/inline-imported.css", 1, referer(Some(s"$PageOrigin/css-page")))
      // the page's unsafe-url policy
      verifyRequestTo("/imported.css", 1, referer(Some(s"$CrossOrigin/style.css")))
      // the stylesheet's origin policy
      verifyRequestTo("/imported-origin.css", 1, referer(Some(s"$CrossOrigin/")))
    }
  }

  it should "honor the page's meta referrer and the referrerpolicy attributes with inferHtmlResources, like Chrome" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/meta-page"))
          .exec(http("next").get("/next")),
        protocolCustomizer = _.inferHtmlResources()
      ).isFailed shouldBe false

      verifyRequestTo("/img-meta", 1, referer(None))
      verifyRequestTo("/img-attr", 1, referer(Some(s"$PageOrigin/meta-page")))
      verifyRequestTo("/next", 1, referer(None))
    }
  }

  it should "ignore the page's meta referrer without inferHtmlResources, as the body isn't buffered" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/meta-page"))
          .exec(http("next").get("/next"))
      ).isFailed shouldBe false

      verifyRequestTo("/next", 1, referer(Some(s"$PageOrigin/meta-page")))
    }
  }

  it should "keep a page reused from the cache as the referrer, with its policy, like Chrome" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("cached1").get("/cached-page"))
          .exec(http("cachedOrigin1").get("/cached-origin"))
          .exec(http("other1").get("/other-page"))
          .exec(http("cached2").get("/cached-page"))
          .exec(http("afterCached").get("/after-cached"))
          .exec(http("other2").get("/other-page"))
          .exec(http("cachedOrigin2").get("/cached-origin"))
          .exec(http("afterCachedOrigin").get("/after-cached-origin"))
      ).isFailed shouldBe false

      // served from the cache
      verifyRequestTo("/cached-page", 1)
      verifyRequestTo("/cached-origin", 1)
      verifyRequestTo("/after-cached", 1, referer(Some(s"$PageOrigin/cached-page")))
      verifyRequestTo("/after-cached-origin", 1, referer(Some(s"$PageOrigin/")))
    }
  }

  it should "keep a revalidated page as the referrer, with the policy of its stored response, like Chrome" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("revalidated1").get("/revalidated-page"))
          .exec(http("other").get("/other-page"))
          .exec(http("revalidated2").get("/revalidated-page"))
          .exec(http("afterRevalidated").get("/after-revalidated"))
      ).isFailed shouldBe false

      verifyRequestTo("/revalidated-page", 2)
      verifyRequestTo("/after-revalidated", 1, referer(Some(s"$PageOrigin/")))
    }
  }

  it should "not override an explicit Referer header" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("explicit").post(s"$CrossOrigin/explicit").body(StringBody("x")).header("Referer", "http://explicit.test/page"))
      ).isFailed shouldBe false

      // the Origin is still derived from the explicit Referer
      verifyRequestTo("/explicit", 1, referer(Some("http://explicit.test/page")), origin(Some("http://explicit.test")))
    }
  }

  it should "send no Referer when disabled" in {
    runWithHttpServer(handler(None)) { implicit httpServer =>
      runScenario(
        scenario("referer")
          .exec(http("page").get("/page?q=1"))
          .exec(http("same").post("/same").body(StringBody("x"))),
        protocolCustomizer = _.disableAutoReferer
      ).isFailed shouldBe false

      verifyRequestTo("/same", 1, referer(None), origin(None))
    }
  }
}
