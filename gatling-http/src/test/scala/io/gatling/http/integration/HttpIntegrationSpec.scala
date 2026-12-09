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

import java.nio.charset.StandardCharsets

import scala.jdk.CollectionConverters._

import io.gatling.commons.stats.OK
import io.gatling.core.CoreDsl
import io.gatling.core.config.GatlingConfiguration
import io.gatling.http.{ HttpDsl, HttpSpec, RecordingStatsEngine }

import io.netty.buffer.Unpooled
import io.netty.channel.ChannelFutureListener
import io.netty.handler.codec.http.{ DefaultFullHttpResponse, HttpHeaderNames => NettyHttpHeaderName, HttpMethod, HttpResponseStatus, HttpVersion }
import io.netty.handler.codec.http.cookie._

class HttpIntegrationSpec extends HttpSpec with CoreDsl with HttpDsl {
  private val regexCheck = super[CoreDsl].regex(_)

  override implicit val configuration: GatlingConfiguration = GatlingConfiguration.loadForTest()

  it should "send cookies returned in redirects in subsequent requests" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/page1") =>
        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.MOVED_PERMANENTLY)
        response
          .headers()
          .set(NettyHttpHeaderName.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie("TestCookie1", "Test1")))
          .set(NettyHttpHeaderName.LOCATION, "/page2")
          .set(NettyHttpHeaderName.CONTENT_LENGTH, 0)

        ctx => ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)

      case HttpRequest(HttpMethod.GET, "/page2") =>
        val bytes = "Hello World".getBytes(StandardCharsets.UTF_8)

        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(bytes))
        response
          .headers()
          .set(NettyHttpHeaderName.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie("TestCookie2", "Test2")))
          .set(NettyHttpHeaderName.CONTENT_LENGTH, bytes.length)

        ctx => ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)

      case HttpRequest(HttpMethod.GET, "/page3") =>
        val bytes = "Hello Again".getBytes(StandardCharsets.UTF_8)

        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(bytes))
        response
          .headers()
          .set(NettyHttpHeaderName.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie("TestCookie2", "Test2")))
          .set(NettyHttpHeaderName.CONTENT_LENGTH, bytes.length)

        ctx => ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("Cookie Redirect")
          .exec(
            http("/page1")
              .get("/page1")
              .check(
                regexCheck("Hello World"),
                currentLocation.is(s"http://localhost:$mockHttpPort/page2")
              )
          )
          .exec(
            http("/page3")
              .get("/page3")
              .check(
                regexCheck("Hello Again")
              )
          )
      )

      session.isFailed shouldBe false

      verifyRequestTo("/page1")
      verifyRequestTo("/page2", 1, checkCookie("TestCookie1", "Test1"))
      verifyRequestTo("/page3", 1, checkCookie("TestCookie1", "Test1"), checkCookie("TestCookie2", "Test2"))
    }
  }

  it should "retrieve linked resources, when resource downloading is enabled" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, path) =>
      sendFile(path.drop(1)) // Drop leading slash in path
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("Resource downloads")
          .exec(
            http("/resourceTest/index.html")
              .get("/resourceTest/index.html")
              .check(
                css("h1").is("Resource Test"),
                regexCheck("<title>Resource Test</title>")
              )
          ),
        protocolCustomizer = _.inferHtmlResources(DenyList(".*/bad_resource.png"))
      )

      session.isFailed shouldBe false

      verifyRequestTo("/resourceTest/index.html")
      verifyRequestTo("/resourceTest/stylesheet.css")
      verifyRequestTo("/resourceTest/script.js")
      verifyRequestTo("/resourceTest/img.png")
      verifyRequestTo("/resourceTest/bad_resource.png", 0)
    }
  }

  private val cssImportHandler: Handler = {
    def respond(contentType: String, content: String): ChannelProcessor = {
      val bytes = content.getBytes(StandardCharsets.UTF_8)
      val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(bytes))
      response
        .headers()
        .set(NettyHttpHeaderName.CONTENT_TYPE, contentType)
        .set(NettyHttpHeaderName.CONTENT_LENGTH, bytes.length)
      ctx => ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)
    }

    {
      case HttpRequest(HttpMethod.GET, "/page")         => respond("text/html", "<html><body>Hello</body></html>")
      case HttpRequest(HttpMethod.GET, "/style.css")    => respond("text/css", """@import url("imported.css");""")
      case HttpRequest(HttpMethod.GET, "/imported.css") => respond("text/css", "body {}")
    }
  }

  private def cssImportScenario =
    scenario("CSS import")
      .exec(
        http("page")
          .get("/page")
          .resources(
            http("style")
              .get("/style.css")
              .check(bodyString.exists)
          )
      )

  it should "fetch the resources imported by an explicit CSS resource, when resource inferring is enabled" in {
    runWithHttpServer(cssImportHandler) { implicit httpServer =>
      val session = runScenario(cssImportScenario, protocolCustomizer = _.inferHtmlResources())

      session.isFailed shouldBe false

      verifyRequestTo("/page")
      verifyRequestTo("/style.css")
      verifyRequestTo("/imported.css")
    }
  }

  it should "not fetch the resources imported by an explicit CSS resource, when resource inferring is disabled" in {
    runWithHttpServer(cssImportHandler) { implicit httpServer =>
      val session = runScenario(cssImportScenario)

      session.isFailed shouldBe false

      verifyRequestTo("/page")
      verifyRequestTo("/style.css")
      verifyRequestTo("/imported.css", 0)
    }
  }

  it should "send requests again without expectation when receiving a 417, reporting both" in {
    val handler: Handler = { case request @ HttpRequest(HttpMethod.POST, "/expect") =>
      val response =
        new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.copiedBuffer(request.content))
      response.headers.set(NettyHttpHeaderName.CONTENT_LENGTH, response.content.readableBytes)
      ctx => ctx.channel.writeAndFlush(response)
    }

    runWithHttpServer(handler, rejectExpectations = true) { implicit httpServer =>
      val statsEngine = new RecordingStatsEngine
      val session = runScenario(
        scenario("Expect")
          .exec(
            http("expect")
              .post("/expect")
              .header(NettyHttpHeaderName.EXPECT, "100-continue")
              .body(StringBody("Hello World"))
              .check(bodyString.is("Hello World"))
          ),
        statsEngine = statsEngine
      )

      session.isFailed shouldBe false
      httpServer.rejectedExpectations.get shouldBe 1
      verifyRequestTo(
        "/expect",
        1,
        request => {
          request.headers.contains(NettyHttpHeaderName.EXPECT) shouldBe false
          request.content.toString(StandardCharsets.UTF_8) shouldBe "Hello World"
        }
      )
      statsEngine.responses shouldBe List(
        ("expect", OK, Some("417")),
        ("expect Retry Without Expect", OK, Some("200"))
      )
    }
  }

  it should "keep working with HTTP/2 enabled after flushing the HTTP cache" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, "/page") =>
      val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
      response.headers.set(NettyHttpHeaderName.CONTENT_LENGTH, 0)
      ctx => ctx.channel.writeAndFlush(response)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("Flush")
          .exec(http("before").get("/page"))
          .exec(flushHttpCache)
          .exec(http("after").get("/page")),
        protocolCustomizer = _.enableHttp2
      )

      session.isFailed shouldBe false
      verifyRequestTo("/page", 2)
    }
  }

  it should "build cached inferred resources from the current session, not from the one that first fetched the page" in {
    def respond(contentType: String, content: String, headers: (CharSequence, String)*): ChannelProcessor = {
      val bytes = content.getBytes(StandardCharsets.UTF_8)
      val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(bytes))
      response.headers.set(NettyHttpHeaderName.CONTENT_TYPE, contentType).set(NettyHttpHeaderName.CONTENT_LENGTH, bytes.length)
      headers.foreach { case (name, value) => response.headers.set(name, value) }
      ctx => ctx.channel.writeAndFlush(response)
    }

    val handler: Handler = {
      // always 200 with the same ETag: the page's inferred resources are served from the cache the second time
      case HttpRequest(HttpMethod.GET, "/page") =>
        respond(
          "text/html",
          """<html><body><img src="/img.png"></body></html>""",
          NettyHttpHeaderName.ETAG -> "\"p1\"",
          NettyHttpHeaderName.CACHE_CONTROL -> "no-cache"
        )
      case HttpRequest(HttpMethod.GET, "/img.png") =>
        respond("image/png", "", NettyHttpHeaderName.CACHE_CONTROL -> "no-store")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("Inferred resources from the cache")
          .exec(addCookie(Cookie("user", "first")))
          .exec(http("page").get("/page"))
          .exec(flushCookieJar)
          .exec(addCookie(Cookie("user", "second")))
          .exec(http("page again").get("/page")),
        protocolCustomizer = _.inferHtmlResources()
      )

      session.isFailed shouldBe false

      httpServer.requests.asScala.filter(_.uri == "/img.png").map(_.headers.get(NettyHttpHeaderName.COOKIE)).toList shouldBe List("user=first", "user=second")
    }
  }

  "HTTP cache" should "only send the validators of each hop's own stored response when following redirects, like Chrome" in {
    val aRequests = new java.util.concurrent.atomic.AtomicInteger

    def respond(status: HttpResponseStatus, headers: (CharSequence, String)*): ChannelProcessor = {
      val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status)
      headers.foreach { case (name, value) => response.headers.set(name, value) }
      response.headers.set(NettyHttpHeaderName.CONTENT_LENGTH, 0)
      ctx => ctx.channel.writeAndFlush(response)
    }

    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/a") =>
        if (aRequests.getAndIncrement() == 0) {
          respond(HttpResponseStatus.OK, NettyHttpHeaderName.ETAG -> "\"a1\"", NettyHttpHeaderName.CACHE_CONTROL -> "max-age=0")
        } else {
          respond(HttpResponseStatus.FOUND, NettyHttpHeaderName.LOCATION -> "/b", NettyHttpHeaderName.CACHE_CONTROL -> "no-store")
        }
      case HttpRequest(HttpMethod.GET, "/b") =>
        respond(HttpResponseStatus.OK, NettyHttpHeaderName.ETAG -> "\"b1\"", NettyHttpHeaderName.CACHE_CONTROL -> "max-age=0")
      case HttpRequest(HttpMethod.GET, "/permanent") =>
        respond(HttpResponseStatus.MOVED_PERMANENTLY, NettyHttpHeaderName.LOCATION -> "/b")
      case HttpRequest(HttpMethod.GET, "/user-redirect") =>
        respond(HttpResponseStatus.FOUND, NettyHttpHeaderName.LOCATION -> "/user-target", NettyHttpHeaderName.CACHE_CONTROL -> "no-store")
      case HttpRequest(HttpMethod.GET, "/user-target") =>
        respond(HttpResponseStatus.OK, NettyHttpHeaderName.CACHE_CONTROL -> "no-store")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("Cache validators and redirects")
          .exec(http("a").get("/a"))
          .exec(http("b").get("/b"))
          // stale /a: revalidated with its own validators, then redirected to /b that must be revalidated with its own ones
          .exec(http("a again").get("/a"))
          // cached permanent redirect: the request is sent straight to /b, with /b's validators
          .exec(http("permanent").get("/permanent"))
          .exec(http("permanent again").get("/permanent"))
          // user validators are carried over to the redirect target
          .exec(http("user").get("/user-redirect").header(NettyHttpHeaderName.IF_NONE_MATCH, "\"user\""))
      )

      session.isFailed shouldBe false

      def ifNoneMatch(path: String): List[String] =
        httpServer.requests.asScala.filter(_.uri == path).map(request => Option(request.headers.get(NettyHttpHeaderName.IF_NONE_MATCH)).getOrElse("-")).toList

      ifNoneMatch("/a") shouldBe List("-", "\"a1\"")
      ifNoneMatch("/b") shouldBe List("-", "\"b1\"", "\"b1\"", "\"b1\"")
      ifNoneMatch("/permanent") shouldBe List("-")
      ifNoneMatch("/user-target") shouldBe List("\"user\"")
    }
  }
}
