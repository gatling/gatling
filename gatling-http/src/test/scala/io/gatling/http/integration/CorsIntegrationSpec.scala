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

import java.util.concurrent.TimeUnit

import io.gatling.commons.stats.{ KO, OK }
import io.gatling.core.CoreDsl
import io.gatling.core.config.GatlingConfiguration
import io.gatling.http.{ HttpDsl, HttpSpec, RecordingStatsEngine }
import io.gatling.http.protocol.HttpProtocolBuilder

import io.netty.channel.ChannelFutureListener
import io.netty.handler.codec.http.{
  DefaultFullHttpResponse,
  FullHttpRequest,
  HttpHeaderNames => NettyHttpHeaderNames,
  HttpMethod,
  HttpResponseStatus,
  HttpVersion
}

class CorsIntegrationSpec extends HttpSpec with CoreDsl with HttpDsl {
  override implicit val configuration: GatlingConfiguration = GatlingConfiguration.loadForTest()

  private val AppOrigin = "http://app.example.test"

  private def respond(status: HttpResponseStatus, headers: (CharSequence, String)*): ChannelProcessor = ctx => {
    val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status)
    headers.foreach { case (name, value) => response.headers.add(name, value) }
    response.headers.set(NettyHttpHeaderNames.CONTENT_LENGTH, 0)
    ctx.channel.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE)
  }

  private def allowOrigin(origin: String): (CharSequence, String) = NettyHttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN -> origin
  private val allowAppOrigin: (CharSequence, String) = allowOrigin(AppOrigin)
  private val allowCredentials: (CharSequence, String) = NettyHttpHeaderNames.ACCESS_CONTROL_ALLOW_CREDENTIALS -> "true"
  private val setCookie: (CharSequence, String) = NettyHttpHeaderNames.SET_COOKIE -> "fromApi=1; Path=/"

  private def preflightAllowing(others: (CharSequence, String)*): ChannelProcessor =
    respond(
      HttpResponseStatus.NO_CONTENT,
      Seq(
        allowAppOrigin,
        NettyHttpHeaderNames.ACCESS_CONTROL_ALLOW_METHODS -> "PUT",
        NettyHttpHeaderNames.ACCESS_CONTROL_ALLOW_HEADERS -> "content-type, x-custom"
      ) ++ others: _*
    )

  private val corsProtocol: HttpProtocolBuilder => HttpProtocolBuilder = _.enableCors.originHeader(AppOrigin)

  private def put(name: String) = http(name).put("/api").header("X-Custom", "1").body(StringBody("{}")).asJson

  private def header(name: CharSequence)(request: FullHttpRequest): Option[String] = Option(request.headers.get(name))

  private def hasHeader(name: CharSequence, value: String)(request: FullHttpRequest): Unit =
    header(name)(request) shouldBe Some(value)

  private def hasNoHeader(name: CharSequence)(request: FullHttpRequest): Unit =
    header(name)(request) shouldBe None

  "enableCors" should "send a preflight without credentials before a non-simple cross-origin request" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.OPTIONS, "/api") => preflightAllowing()
      case HttpRequest(HttpMethod.PUT, "/api")     => respond(HttpResponseStatus.OK, allowAppOrigin)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val statsEngine = new RecordingStatsEngine
      val session = runScenario(
        scenario("CORS").exec(addCookie(Cookie("sid", "1"))).exec(put("put")),
        protocolCustomizer = corsProtocol,
        statsEngine = statsEngine
      )

      session.isFailed shouldBe false
      verifyRequestTo(
        "/api",
        2,
        hasHeader(NettyHttpHeaderNames.ORIGIN, AppOrigin),
        // credentials mode defaults to same-origin
        hasNoHeader(NettyHttpHeaderNames.COOKIE)
      )
      val preflight = httpServer.requests.peek()
      preflight.method shouldBe HttpMethod.OPTIONS
      hasHeader(NettyHttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD, "PUT")(preflight)
      hasHeader(NettyHttpHeaderNames.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-custom")(preflight)
      statsEngine.responses shouldBe List(("put Preflight", OK, Some("204")), ("put", OK, Some("200")))
    }
  }

  it should "send no preflight for a simple cross-origin request" in {
    val handler: Handler = { case HttpRequest(HttpMethod.POST, "/api") =>
      respond(HttpResponseStatus.OK, allowOrigin("*"))
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(http("post").post("/api").body(StringBody("x")).header("Content-Type", "text/plain;charset=UTF-8")),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1)
    }
  }

  it should "cache preflight results" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.OPTIONS, "/api") => preflightAllowing(NettyHttpHeaderNames.ACCESS_CONTROL_MAX_AGE -> "600")
      case HttpRequest(HttpMethod.PUT, "/api")     => respond(HttpResponseStatus.OK, allowAppOrigin)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("CORS").exec(put("put1")).exec(put("put2")), protocolCustomizer = corsProtocol)

      session.isFailed shouldBe false
      verifyRequestTo("/api", 3)
    }
  }

  it should "not cache preflight results with a negative max age" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.OPTIONS, "/api") => preflightAllowing(NettyHttpHeaderNames.ACCESS_CONTROL_MAX_AGE -> "-1")
      case HttpRequest(HttpMethod.PUT, "/api")     => respond(HttpResponseStatus.OK, allowAppOrigin)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("CORS").exec(put("put1")).exec(put("put2")), protocolCustomizer = corsProtocol)

      session.isFailed shouldBe false
      verifyRequestTo("/api", 4)
    }
  }

  it should "not send the request when the preflight fails, and report both as failures" in {
    val handler: Handler = { case HttpRequest(HttpMethod.OPTIONS, "/api") =>
      respond(HttpResponseStatus.NOT_FOUND)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val statsEngine = new RecordingStatsEngine
      val session = runScenario(scenario("CORS").exec(put("put")), protocolCustomizer = corsProtocol, statsEngine = statsEngine)

      session.isFailed shouldBe true
      verifyRequestTo("/api", 1, request => request.method shouldBe HttpMethod.OPTIONS)
      statsEngine.responses shouldBe List(("put Preflight", KO, Some("404")), ("put", KO, None))
    }
  }

  it should "fail a response without CORS headers, skip its checks and not store its cookies" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/api")  => respond(HttpResponseStatus.OK, setCookie)
      case HttpRequest(HttpMethod.GET, "/next") => respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS")
          .exec(http("api").get("/api").check(status.saveAs("status")))
          .exec(http("next").get("/next").disableCors),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe true
      session.contains("status") shouldBe false
      verifyRequestTo("/next", 1, hasNoHeader(NettyHttpHeaderNames.COOKIE))
    }
  }

  it should "not store the cookies of a cross-origin response with the same-origin credentials mode, even when it passes the CORS check" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/api")  => respond(HttpResponseStatus.OK, allowOrigin("*"), setCookie)
      case HttpRequest(HttpMethod.GET, "/next") => respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(http("api").get("/api")).exec(http("next").get("/next").disableCors),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/next", 1, hasNoHeader(NettyHttpHeaderNames.COOKIE))
    }
  }

  "credentials(Include)" should "send cookies, and store them even when the CORS check fails" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.OPTIONS, "/api") => preflightAllowing(allowCredentials)
      case HttpRequest(HttpMethod.PUT, "/api")     => respond(HttpResponseStatus.OK, allowAppOrigin, allowCredentials)
      // no Access-Control-Allow-Credentials
      case HttpRequest(HttpMethod.GET, "/api")  => respond(HttpResponseStatus.OK, allowAppOrigin, setCookie)
      case HttpRequest(HttpMethod.GET, "/next") => respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS")
          .exec(addCookie(Cookie("sid", "1")))
          .exec(put("put"))
          .exec(http("api").get("/api"))
          .exec(http("next").get("/next").disableCors),
        protocolCustomizer = corsProtocol.andThen(_.credentials(Credentials.Include))
      )

      session.isFailed shouldBe true
      verifyRequestTo("/api", 3)
      val requests = httpServer.requests.toArray(Array.empty[FullHttpRequest]).toList
      requests.collect { case r if r.method == HttpMethod.OPTIONS => header(NettyHttpHeaderNames.COOKIE)(r) } shouldBe List(None)
      requests.collect { case r if r.method == HttpMethod.PUT => header(NettyHttpHeaderNames.COOKIE)(r) } shouldBe List(Some("sid=1"))
      verifyRequestTo("/next", 1, checkCookie("fromApi", "1"))
    }
  }

  it should "be overridable per request" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, "/api") =>
      respond(HttpResponseStatus.OK, allowAppOrigin, allowCredentials)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(addCookie(Cookie("sid", "1"))).exec(http("api").get("/api").credentials(Credentials.Include)),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1, checkCookie("sid", "1"))
    }
  }

  "CORS" should "be disabled by default" in {
    val handler: Handler = { case HttpRequest(HttpMethod.PUT, "/api") =>
      respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(addCookie(Cookie("sid", "1"))).exec(put("put").credentials(Credentials.Omit)),
        protocolCustomizer = _.originHeader(AppOrigin)
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1, checkCookie("sid", "1"))
    }
  }

  it should "reject credentials on a protocol without enableCors" in {
    an[IllegalArgumentException] should be thrownBy http.credentials(Credentials.Omit).build
  }

  it should "be disabled per request with disableCors" in {
    val handler: Handler = { case HttpRequest(HttpMethod.PUT, "/api") =>
      respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(addCookie(Cookie("sid", "1"))).exec(put("put").disableCors),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1, checkCookie("sid", "1"))
    }
  }

  it should "not apply to requests whose Origin is derived from the Referer" in {
    val handler: Handler = { case HttpRequest(HttpMethod.PUT, "/api") =>
      respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS").exec(put("put").header(HttpHeaderNames.Referer, s"$AppOrigin/page")),
        protocolCustomizer = _.enableCors
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1, hasHeader(NettyHttpHeaderNames.ORIGIN, AppOrigin))
    }
  }

  it should "not apply to hand-written preflights, but send them without credentials" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.OPTIONS, "/api") => respond(HttpResponseStatus.OK, setCookie)
      case HttpRequest(HttpMethod.GET, "/next")    => respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS")
          .exec(addCookie(Cookie("sid", "1")))
          .exec(
            http("preflight")
              .options("/api")
              .header(NettyHttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
              .credentials(Credentials.Include)
          )
          .exec(http("next").get("/next").disableCors),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/api", 1, hasNoHeader(NettyHttpHeaderNames.COOKIE))
      // the preflight response's cookie wasn't stored: only sid is sent
      verifyRequestTo("/next", 1, hasHeader(NettyHttpHeaderNames.COOKIE, "sid=1"))
    }
  }

  it should "taint the origin after a cross-origin redirect" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/redirect") =>
        respond(HttpResponseStatus.FOUND, allowOrigin("*"), NettyHttpHeaderNames.LOCATION -> s"http://127.0.0.1:$mockHttpPort/target")
      case HttpRequest(HttpMethod.GET, "/target") => respond(HttpResponseStatus.OK, allowOrigin("null"))
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("CORS").exec(http("redirect").get("/redirect")), protocolCustomizer = corsProtocol)

      session.isFailed shouldBe false
      verifyRequestTo("/target", 1, hasHeader(NettyHttpHeaderNames.ORIGIN, "null"))
    }
  }

  it should "check redirect responses" in {
    val handler: Handler = { case HttpRequest(HttpMethod.GET, "/redirect") =>
      respond(HttpResponseStatus.FOUND, NettyHttpHeaderNames.LOCATION -> "/target")
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(scenario("CORS").exec(http("redirect").get("/redirect")), protocolCustomizer = corsProtocol)

      session.isFailed shouldBe true
      verifyRequestTo("/target", 0)
    }
  }

  it should "send preflights for explicit resources" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/page")    => respond(HttpResponseStatus.OK)
      case HttpRequest(HttpMethod.OPTIONS, "/api") => preflightAllowing(NettyHttpHeaderNames.ACCESS_CONTROL_MAX_AGE -> "600")
      case HttpRequest(HttpMethod.PUT, "/api")     => respond(HttpResponseStatus.OK, allowAppOrigin)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val statsEngine = new RecordingStatsEngine
      val session = runScenario(
        scenario("CORS")
          .exec(http("page").get("/page").disableCors.resources(put("res")))
          .exec(put("put")),
        protocolCustomizer = corsProtocol,
        statsEngine = statsEngine
      )

      session.isFailed shouldBe false
      // the preflight result cached by the resource is used by the next request
      verifyRequestTo("/api", 3)
      statsEngine.responses.map(_._1) shouldBe List("page", "res Preflight", "res", "put")
    }
  }

  it should "not lose the session updates of resources completing while a resource's preflight is in flight" in {
    val handler: Handler = {
      case HttpRequest(HttpMethod.GET, "/page")    => respond(HttpResponseStatus.OK)
      case HttpRequest(HttpMethod.OPTIONS, "/api") =>
        ctx => ctx.executor.schedule((() => preflightAllowing()(ctx)): Runnable, 500, TimeUnit.MILLISECONDS): Unit
      case HttpRequest(HttpMethod.PUT, "/api")    => respond(HttpResponseStatus.OK, allowAppOrigin)
      case HttpRequest(HttpMethod.GET, "/cookie") => respond(HttpResponseStatus.OK, NettyHttpHeaderNames.SET_COOKIE -> "fromResource=1; Path=/")
      case HttpRequest(HttpMethod.GET, "/next")   => respond(HttpResponseStatus.OK)
    }

    runWithHttpServer(handler) { implicit httpServer =>
      val session = runScenario(
        scenario("CORS")
          .exec(http("page").get("/page").disableCors.resources(put("res"), http("cookie").get("/cookie").disableCors))
          .exec(http("next").get("/next").disableCors),
        protocolCustomizer = corsProtocol
      )

      session.isFailed shouldBe false
      verifyRequestTo("/next", 1, hasHeader(NettyHttpHeaderNames.COOKIE, "fromResource=1"))
    }
  }
}
