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
import java.util.concurrent.atomic.AtomicInteger

import scala.concurrent.duration._
import scala.jdk.CollectionConverters._

import io.gatling.core.CoreDsl
import io.gatling.core.config.GatlingConfiguration
import io.gatling.http.{ HttpDsl, HttpSpec }

import io.netty.buffer.Unpooled
import io.netty.channel.ChannelFutureListener
import io.netty.handler.codec.http.{
  DefaultFullHttpResponse,
  DefaultHttpContent,
  DefaultHttpResponse,
  HttpHeaderNames => NettyHeaderNames,
  HttpHeaderValues => NettyHeaderValues,
  HttpMethod,
  HttpResponseStatus,
  HttpVersion
}
import io.netty.handler.codec.http.cookie.{ DefaultCookie, ServerCookieEncoder }

class SseIntegrationSpec extends HttpSpec with CoreDsl with HttpDsl {
  override implicit val configuration: GatlingConfiguration = GatlingConfiguration.loadForTest()

  // sends the events right away and keeps the stream open
  private def streamEvents(events: String*): Handler = { case _ => sendEvents(events.map(data => s"data: $data\n\n").mkString) }

  private def sendEvents(stream: String): ChannelProcessor =
    ctx => {
      val response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
      response.headers
        .set(NettyHeaderNames.CONTENT_TYPE, "text/event-stream")
        .set(NettyHeaderNames.TRANSFER_ENCODING, NettyHeaderValues.CHUNKED)
      ctx.write(response)
      ctx.writeAndFlush(new DefaultHttpContent(Unpooled.copiedBuffer(stream, UTF_8)))
    }

  @SuppressWarnings(Array("org.wartremover.warts.DefaultArguments"))
  private def redirect(status: HttpResponseStatus, location: String, setCookie: Option[(String, String)] = None): ChannelProcessor = {
    val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status)
    response.headers
      .set(NettyHeaderNames.LOCATION, location)
      .set(NettyHeaderNames.CONTENT_LENGTH, 0)
    setCookie.foreach { case (name, value) =>
      response.headers.set(NettyHeaderNames.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie(name, value)))
    }
    ctx => ctx.writeAndFlush(response)
  }

  "connect" should "follow redirects" in {
    for (
      status <- List(
        HttpResponseStatus.MOVED_PERMANENTLY,
        HttpResponseStatus.FOUND,
        HttpResponseStatus.SEE_OTHER,
        HttpResponseStatus.TEMPORARY_REDIRECT,
        HttpResponseStatus.PERMANENT_REDIRECT
      )
    ) {
      val handler: Handler = {
        case HttpRequest(HttpMethod.GET, "/redirect") => redirect(status, "/sse")
        case HttpRequest(HttpMethod.GET, "/sse")      => sendEvents("data: one\n\n")
      }

      runWithHttpServer(handler) { implicit httpServer =>
        val session = runScenario(
          scenario("sse").exec(
            sse("connect").get("/redirect").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
            sse("close").close
          )
        )

        withClue(s"status $status: ") {
          session.isFailed shouldBe false
          verifyRequestTo("/sse")
        }
      }
    }
  }

  it should "send the cookies set by a redirect and store them in the session" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") => redirect(HttpResponseStatus.PERMANENT_REDIRECT, "/sse", Some("redirectCookie" -> "foo"))
      case HttpRequest(HttpMethod.GET, "/sse")      => sendEvents("data: one\n\n")
      case HttpRequest(HttpMethod.GET, "/after")    =>
        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
        response.headers.set(NettyHeaderNames.CONTENT_LENGTH, 0)
        ctx => ctx.writeAndFlush(response)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/redirect").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
          sse("close").close,
          http("after").get("/after")
        )
      )

      session.isFailed shouldBe false
      verifyRequestTo("/sse", 1, checkCookie("redirectCookie", "foo"))
      verifyRequestTo("/after", 1, checkCookie("redirectCookie", "foo"))
    }
  }

  it should "fail when exceeding maxRedirects" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect1") => redirect(HttpResponseStatus.FOUND, "/redirect2")
      case HttpRequest(HttpMethod.GET, "/redirect2") => redirect(HttpResponseStatus.FOUND, "/sse")
      case HttpRequest(HttpMethod.GET, "/sse")       => sendEvents("data: one\n\n")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(sse("connect").get("/redirect1")),
        protocolCustomizer = _.maxRedirects(1)
      )

      session.isFailed shouldBe true
      // exactly one redirect was followed
      verifyRequestTo("/redirect2", 1)
      verifyRequestTo("/sse", 0)
    }
  }

  it should "fail when a redirect has no Location" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, "/redirect") =>
      val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.FOUND)
      response.headers.set(NettyHeaderNames.CONTENT_LENGTH, 0)
      ctx => ctx.writeAndFlush(response)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("sse").exec(sse("connect").get("/redirect")))

      session.isFailed shouldBe true
    }
  }

  it should "fail, not hang, when a redirect has a malformed Location" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, "/redirect") =>
      redirect(HttpResponseStatus.FOUND, "http://[malformed")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("sse").exec(sse("connect").get("/redirect")))

      session.isFailed shouldBe true
    }
  }

  it should "not follow redirects when disabled" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") => redirect(HttpResponseStatus.FOUND, "/sse")
      case HttpRequest(HttpMethod.GET, "/sse")      => sendEvents("data: one\n\n")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(sse("connect").get("/redirect")),
        protocolCustomizer = _.disableFollowRedirect
      )

      session.isFailed shouldBe true
      verifyRequestTo("/sse", 0)
    }
  }

  it should "reconnect to the redirected URL, like Chrome" in {
    val sseRequests = new AtomicInteger
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") => redirect(HttpResponseStatus.TEMPORARY_REDIRECT, "/sse")
      case HttpRequest(HttpMethod.GET, "/sse")      =>
        if (sseRequests.getAndIncrement() == 0) {
          // first connection drops after one event
          ctx =>
            sendEvents("retry: 100\nid: 1\ndata: one\n\n")(ctx)
            ctx.channel.close()
        } else {
          sendEvents("data: two\n\n")
        }
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/redirect").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
          sse("reconnected").setCheck.await(2.seconds)(sse.checkMessage("two").check(jsonPath("$.data").is("two"))),
          sse("close").close
        )
      )

      session.isFailed shouldBe false
      verifyRequestTo("/redirect")
      verifyRequestTo("/sse", 2)
      httpServer.requests.asScala.filter(_.uri == "/sse").last.headers.get("Last-Event-ID") shouldBe "1"
    }
  }

  it should "send the cookies set by the previous connection when reconnecting, like Chrome" in {
    val sseRequests = new AtomicInteger
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") => redirect(HttpResponseStatus.FOUND, "/sse", Some("redirectCookie" -> "foo"))
      case HttpRequest(HttpMethod.GET, "/sse")      =>
        sseRequests.getAndIncrement() match {
          case 0 =>
            // first connection sets a sticky session cookie, then drops after one event
            ctx => {
              val response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
              response.headers
                .set(NettyHeaderNames.CONTENT_TYPE, "text/event-stream")
                .set(NettyHeaderNames.TRANSFER_ENCODING, NettyHeaderValues.CHUNKED)
                .set(NettyHeaderNames.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie("sticky", "1")))
              ctx.write(response)
              ctx.writeAndFlush(new DefaultHttpContent(Unpooled.copiedBuffer("retry: 100\nid: 1\ndata: one\n\n", UTF_8)))
              ctx.channel.close()
            }
          case _ => sendEvents("data: two\n\n")
        }
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/redirect").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
          sse("reconnected").setCheck.await(2.seconds)(sse.checkMessage("two").check(jsonPath("$.data").is("two"))),
          sse("close").close
        )
      )

      session.isFailed shouldBe false
      verifyRequestTo("/redirect")
      val reconnection = httpServer.requests.asScala.filter(_.uri == "/sse").toList match {
        case List(_, reconnection) => reconnection
        case requests              => fail(s"Expected 2 requests to /sse, got ${requests.size}")
      }
      checkCookie("redirectCookie", "foo")(reconnection)
      checkCookie("sticky", "1")(reconnection)
    }
  }

  it should "keep Last-Event-ID when a reconnection is redirected" in {
    val sseRequests = new AtomicInteger
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/sse") =>
        if (sseRequests.getAndIncrement() == 0) {
          // first connection drops after one event
          ctx =>
            sendEvents("retry: 100\nid: 1\ndata: one\n\n")(ctx)
            ctx.channel.close()
        } else {
          redirect(HttpResponseStatus.TEMPORARY_REDIRECT, "/sse2")
        }
      case HttpRequest(HttpMethod.GET, "/sse2") => sendEvents("data: two\n\n")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/sse").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
          sse("reconnected").setCheck.await(2.seconds)(sse.checkMessage("two").check(jsonPath("$.data").is("two"))),
          sse("close").close
        )
      )

      session.isFailed shouldBe false
      verifyRequestTo("/sse", 2)
      verifyRequestTo("/sse2", 1, request => request.headers.get("Last-Event-ID") shouldBe "1")
    }
  }

  it should "only send the cookies of the redirect target's origin on a cross-origin redirect" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") =>
        redirect(HttpResponseStatus.FOUND, s"http://127.0.0.1:$mockHttpPort/sse", Some("redirectCookie" -> "foo"))
      case HttpRequest(HttpMethod.GET, "/sse") =>
        ctx => {
          val response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
          response.headers
            .set(NettyHeaderNames.CONTENT_TYPE, "text/event-stream")
            .set(NettyHeaderNames.TRANSFER_ENCODING, NettyHeaderValues.CHUNKED)
            .set(NettyHeaderNames.SET_COOKIE, ServerCookieEncoder.STRICT.encode(new DefaultCookie("sseCookie", "bar")))
          ctx.write(response)
          ctx.writeAndFlush(new DefaultHttpContent(Unpooled.copiedBuffer("data: one\n\n", UTF_8)))
        }
      case HttpRequest(HttpMethod.GET, "/after") =>
        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
        response.headers.set(NettyHeaderNames.CONTENT_LENGTH, 0)
        ctx => ctx.writeAndFlush(response)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/redirect").await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
          sse("close").close,
          // same origin as the redirect, not as the SSE stream
          http("after").get("/after")
        )
      )

      session.isFailed shouldBe false
      // the cookie set by localhost isn't sent to 127.0.0.1
      verifyRequestTo("/sse", 1, request => request.headers.get(NettyHeaderNames.COOKIE) shouldBe null)
      // the cookie set by 127.0.0.1 is stored under 127.0.0.1, so not sent to localhost
      verifyRequestTo("/after", 1, checkCookie("redirectCookie", "foo"), request => request.headers.get(NettyHeaderNames.COOKIE) should not include "sseCookie")
    }
  }

  it should "switch to GET and drop the body on 301, 302 and 303, keep the method and body on 307 and 308" in {
    for (
      (status, expectedMethod, expectedBody) <- List(
        (HttpResponseStatus.MOVED_PERMANENTLY, HttpMethod.GET, ""),
        (HttpResponseStatus.FOUND, HttpMethod.GET, ""),
        (HttpResponseStatus.SEE_OTHER, HttpMethod.GET, ""),
        (HttpResponseStatus.TEMPORARY_REDIRECT, HttpMethod.POST, "payload"),
        (HttpResponseStatus.PERMANENT_REDIRECT, HttpMethod.POST, "payload")
      )
    ) {
      val handler: Handler = {
        case HttpRequest(HttpMethod.POST, "/redirect") => redirect(status, "/sse")
        case HttpRequest(_, "/sse")                    => sendEvents("data: one\n\n")
      }

      runWithHttpServer(handler) { implicit httpServer =>
        val session = runScenario(
          scenario("sse").exec(
            sse("connect")
              .post("/redirect")
              .body(StringBody("payload"))
              .await(1.second)(sse.checkMessage("one").check(jsonPath("$.data").is("one"))),
            sse("close").close
          )
        )

        withClue(s"status $status: ") {
          session.isFailed shouldBe false
          verifyRequestTo(
            "/sse",
            1,
            request => request.method shouldBe expectedMethod,
            request => request.content.toString(UTF_8) shouldBe expectedBody
          )
        }
      }
    }
  }

  "setCheck" should "match events received before the check was set, keeping the non-matching ones for later setChecks" in {
    runWithHttpServer(streamEvents("one", "two")) { _ =>
      val session = runScenario(
        scenario("sse").exec(
          // no check: events are received while idle
          sse("connect").get("/sse"),
          pause(500.millis),
          sse("second").setCheck.await(1.second)(sse.checkMessage("second").matching(jsonPath("$.data").is("two"))),
          sse("first").setCheck.await(1.second)(sse.checkMessage("first").matching(jsonPath("$.data").is("one"))),
          sse("close").close
        ),
        protocolCustomizer = _.sseSetCheckBuffer(10, 5.seconds)
      )

      session.isFailed shouldBe false
    }
  }

  it should "match events that didn't match a previous check" in {
    runWithHttpServer(streamEvents("one", "two")) { _ =>
      val session = runScenario(
        scenario("sse").exec(
          // "one" arrives while checking for "two"
          sse("connect").get("/sse").await(1.second)(sse.checkMessage("second").matching(jsonPath("$.data").is("two"))),
          sse("first").setCheck.await(1.second)(sse.checkMessage("first").matching(jsonPath("$.data").is("one"))),
          sse("close").close
        ),
        protocolCustomizer = _.sseSetCheckBuffer(10, 5.seconds)
      )

      session.isFailed shouldBe false
    }
  }

  it should "retry the events that didn't match a check against the next checks of the sequence" in {
    runWithHttpServer(streamEvents("one", "two")) { _ =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/sse"),
          pause(500.millis),
          // "one" doesn't match the first check but matches the second one
          sse("both").setCheck.await(1.second)(
            sse.checkMessage("second").matching(jsonPath("$.data").is("two")),
            sse.checkMessage("first").matching(jsonPath("$.data").is("one"))
          ),
          sse("close").close
        ),
        protocolCustomizer = _.sseSetCheckBuffer(10, 5.seconds)
      )

      session.isFailed shouldBe false
    }
  }

  it should "not match events received before the check was set by default" in {
    runWithHttpServer(streamEvents("one")) { _ =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/sse"),
          pause(500.millis),
          sse("first").setCheck.await(1.second)(sse.checkMessage("first").check(jsonPath("$.data").is("one"))),
          sse("close").close
        )
      )

      session.isFailed shouldBe true
    }
  }

  it should "not match events older than the buffer max age" in {
    runWithHttpServer(streamEvents("one")) { _ =>
      val session = runScenario(
        scenario("sse").exec(
          sse("connect").get("/sse"),
          pause(500.millis),
          sse("first").setCheck.await(1.second)(sse.checkMessage("first").check(jsonPath("$.data").is("one"))),
          sse("close").close
        ),
        protocolCustomizer = _.sseSetCheckBuffer(10, 100.millis)
      )

      session.isFailed shouldBe true
    }
  }
}
