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

package io.gatling.recorder.render.template

import java.nio.file.Path

import io.gatling.recorder.cli.RecorderArgs
import io.gatling.recorder.config.{ ConfigKeys, RecorderConfiguration }
import io.gatling.recorder.config.ConfigKeys.http.{ UseMethodAndUriAsPostfix, UseSimulationAsPrefix }
import io.gatling.recorder.render.{ RequestBodyParams, RequestElement }

import io.netty.handler.codec.http.{ DefaultHttpHeaders, EmptyHttpHeaders, HttpHeaders }
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class RequestTemplateSpec extends AnyFlatSpecLike with Matchers {
  @SuppressWarnings(Array("org.wartremover.warts.DefaultArguments"))
  private def recorderConfig(extra: Map[String, _ <: Any] = Map.empty): RecorderConfiguration =
    RecorderConfiguration.testConfig(
      RecorderArgs(simulationsFolder = Path.of(""), resourcesFolder = Path.of(""), pkg = None, className = None, format = None),
      extra
    )
  private val url = "http://gatling.io/path1/file1"
  private val simulationClass = "Simulation Class"

  private def mockRequestBody(paramName: String, paramValue: String) = RequestBodyParams(List((paramName, paramValue)))
  private def mockRequestElement(paramName: String, paramValue: String) =
    new RequestElement(url, "post", EmptyHttpHeaders.INSTANCE, Some(mockRequestBody(paramName, paramValue)), EmptyHttpHeaders.INSTANCE, None, 200, Nil, Nil)

  "request template" should "not wrap with joinStrings strings shorter than 65535 characters" in {
    val config = recorderConfig()
    val mockedRequest1 = mockRequestElement("name", "short")
    val res1 = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest1,
      ExtractedUris(Seq(mockedRequest1), config.core.format),
      cors = false
    )
    res1 should include(".formParam(\"name\", \"short\")")

    val mockedRequest2 = mockRequestElement("name", "1" * 65534)
    val res2 = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest2,
      ExtractedUris(Seq(mockedRequest2), config.core.format),
      cors = false
    )
    res2 should not include "Seq"
    res2 should not include ".mkString"
  }

  it should "wrap with joinStrings strings with not less than 65535 characters" in {
    val config = recorderConfig()
    val mockedRequest = mockRequestElement("name", "a" * 65535)
    val res = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest,
      ExtractedUris(Seq(mockedRequest), config.core.format),
      cors = false
    )
    res should include("Seq(\"" + "a" * 65534 + "\", \"a\").mkString")
  }

  it should "use request as prefix by default" in {
    val config = recorderConfig()
    val mockedRequest1 = mockRequestElement("name", "short")
    val res1 = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest1,
      ExtractedUris(Seq(mockedRequest1), config.core.format),
      cors = false
    )
    res1 should include("request_0")
  }

  it should "use simulation as prefix when requested" in {
    val mockedRequest1 = mockRequestElement("name", "short")
    implicit val config: RecorderConfiguration = recorderConfig(Map(UseSimulationAsPrefix -> true))
    val res1 = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest1,
      ExtractedUris(Seq(mockedRequest1), config.core.format),
      cors = false
    )
    res1 should include(s"${simulationClass}_0")
    res1 should not include "request_0"
  }

  it should "use method and URI as postfix when requested" in {
    val mockedRequest1 = mockRequestElement("name", "short")
    implicit val config: RecorderConfiguration = recorderConfig(Map(UseMethodAndUriAsPostfix -> true))
    val res1 = new RequestTemplate(Map.empty, Map.empty, config).render(
      simulationClass,
      mockedRequest1,
      ExtractedUris(Seq(mockedRequest1), config.core.format),
      cors = false
    )
    res1 should include("request_0:post_http://gatling.io/path1/file1")
  }

  private def headers(entries: (String, String)*): HttpHeaders =
    entries.foldLeft(new DefaultHttpHeaders(false): HttpHeaders) { case (acc, (name, value)) => acc.add(name, value) }

  private def corsRequest(requestHeaders: HttpHeaders, responseHeaders: HttpHeaders): RequestElement =
    new RequestElement("https://api.gatling.io/data", "PUT", requestHeaders, None, responseHeaders, None, 200, Nil, Nil)

  private def renderCors(request: RequestElement, cors: Boolean, config: RecorderConfiguration): String =
    new RequestTemplate(Map.empty, Map.empty, config).render(simulationClass, request, ExtractedUris(Seq(request), config.core.format), cors)

  it should "render CORS settings only when CORS is enabled" in {
    val config = recorderConfig()
    val credentialed =
      corsRequest(headers("Origin" -> "https://app.gatling.io", "Cookie" -> "sid=1"), headers("Access-Control-Allow-Origin" -> "https://app.gatling.io"))
    val navigation = corsRequest(headers("Origin" -> "https://app.gatling.io", "Sec-Fetch-Mode" -> "navigate"), EmptyHttpHeaders.INSTANCE)

    renderCors(credentialed, cors = true, config) should include(".credentials(Credentials.INCLUDE)")
    renderCors(credentialed, cors = false, config) should not include "credentials"
    renderCors(navigation, cors = true, config) should include(".disableCors()")
    renderCors(navigation, cors = false, config) should not include "disableCors"
  }

  it should "render CORS settings with the Scala DSL" in {
    val config = recorderConfig(Map(ConfigKeys.core.Format -> "scala"))
    val credentialed =
      corsRequest(headers("Origin" -> "https://app.gatling.io", "Cookie" -> "sid=1"), headers("Access-Control-Allow-Origin" -> "https://app.gatling.io"))
    val navigation = corsRequest(headers("Origin" -> "https://app.gatling.io", "Sec-Fetch-Mode" -> "navigate"), EmptyHttpHeaders.INSTANCE)

    renderCors(credentialed, cors = true, config) should include(".credentials(Credentials.Include)")
    val renderedNavigation = renderCors(navigation, cors = true, config)
    renderedNavigation should include(".disableCors")
    renderedNavigation should not include ".disableCors()"
  }

  it should "escape bad characters in request postfix" in {
    val postfix = RequestTemplate.sanitizeRequestPostfix("POST_https://gatling.io/hello?to=\"john\\doe\"&hobbies={a,b;c\\d}")
    postfix should equal("POST_https://gatling.io/hello?to=_john_doe_&hobbies=_a_b_c_d_")
  }
}
