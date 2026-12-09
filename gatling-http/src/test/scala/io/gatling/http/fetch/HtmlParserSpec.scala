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

import java.nio.charset.StandardCharsets.UTF_8

import scala.util.Using

import io.gatling.http.client.referrer.ReferrerPolicy
import io.gatling.http.client.uri.Uri

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class HtmlParserSpec extends AnyFlatSpecLike with Matchers {
  private val htmlContent = Using.resource(getClass.getClassLoader.getResourceAsStream("akka.io.html")) { is =>
    new String(is.readAllBytes(), UTF_8).toCharArray
  }

  private def embeddedResources(documentUri: String, htmlContent: Array[Char]) =
    new HtmlParser().getEmbeddedResources(Uri.create(documentUri), htmlContent)

  private def css(url: String) = CssResource(Uri.create(url), ResourceReferrer.Page)
  private def basic(url: String) = BasicResource(Uri.create(url), ResourceReferrer.Page)

  "parsing akka.io page" should "extract all urls" in {
    embeddedResources("http://akka.io", htmlContent) shouldBe List(
      basic("http://akka.io/resources/favicon.ico"),
      css("http://akka.io/resources/stylesheets/style.css"),
      css("http://fonts.googleapis.com/css?family=Exo:300,400,600,700"),
      css("http://akka.io/resources/stylesheets/prettify-frontpage.css"),
      css("http://akka.io/resources/stylesheets/base.css"),
      basic("http://akka.io/resources/images/logo-small.png"),
      basic("http://akka.io/resources/images/logo_dropshadow.png"),
      basic("http://akka.io/resources/images/scala-sm.png"),
      basic("http://akka.io/resources/images/ubs.png"),
      basic("http://akka.io/resources/images/klout.png"),
      basic("http://akka.io/resources/images/ign.png"),
      basic("http://akka.io/resources/images/tdc.png"),
      basic("http://akka.io/resources/images/vmware.png"),
      basic("http://akka.io/resources/images/csc.png"),
      basic("http://akka.io/resources/images/moshimonsters.png"),
      basic("http://akka.io/resources/images/amazon.png"),
      basic("http://akka.io/resources/images/zeebox.png"),
      basic("http://akka.io/resources/images/creditsuisse.png"),
      basic("http://akka.io/resources/images/autodesk.png"),
      basic("http://akka.io/resources/images/atos.png"),
      basic("http://akka.io/resources/images/blizzard.png"),
      basic("http://akka.io/resources/images/rss.png"),
      basic("http://akka.io/resources/images/watermark.png"),
      basic("http://akka.io/resources/javascript/jquery.js"),
      basic("http://akka.io/resources/javascript/prettify.js"),
      basic("http://akka.io/resources/javascript/slideleft.js"),
      basic("http://akka.io/resources/javascript/jquery.livetwitter.js"),
      basic("http://akka.io/resources/javascript/livetwitter.js"),
      basic("http://akka.io/resources/javascript/jquery.rss.min.js"),
      basic("http://akka.io/resources/javascript/blogfeed.js"),
      basic("http://akka.io/resources/javascript/moment.js"),
      basic("http://akka.io/resources/javascript/dateparse.js"),
      basic("http://akka.io/resources/javascript/jquery.scrollTo-1.4.2-min.js"),
      basic("http://akka.io/resources/javascript/jquery.localscroll-1.2.7-min.js"),
      basic("http://akka.io/resources/javascript/jquery.serialScroll-1.2.2-min.js"),
      basic("http://akka.io/resources/javascript/sliderbox.js")
    )
  }

  it should "ignore nested conditional comments" in {
    val html =
      """<!DOCTYPE html>
      <html>
        <body>
          <!--[if gt IE 5]>
          <link rel="stylesheet" type="text/css" href="style.css">
        <![endif]-->
        </body>
      </html>
      """.toCharArray

    embeddedResources("http://example.com/", html) shouldBe empty
  }

  it should "extract prefetch links" in {
    val html =
      """<!DOCTYPE html>
      <html>
        <head>
          <title>Test page</title>
          <link href="/resources/test-prefetch.js" rel="prefetch">
          <link href="/resources/test-prefetch2.css" rel="prefetch">
        </head>
        <body>
          <script src="/resources/app.js"></script>
        </body>
      </html>
      """.toCharArray

    embeddedResources("http://example.com/", html) shouldBe List(
      basic("http://example.com/resources/test-prefetch.js"),
      css("http://example.com/resources/test-prefetch2.css"),
      basic("http://example.com/resources/app.js")
    )
  }

  "parsing a page with an inline style" should "extract its @import" in {
    embeddedResources(
      "http://a.test/page",
      """<style>@import url("http://b.test/inline.css");</style><link rel="stylesheet" href="http://b.test/style.css">""".toCharArray
    ) shouldBe List(css("http://b.test/inline.css"), css("http://b.test/style.css"))
  }

  "parsing a page with referrerpolicy attributes" should "give their policy to the img, script and link resources" in {
    def withPolicy(policy: ReferrerPolicy) = ResourceReferrer(None, Some(policy))
    embeddedResources(
      "http://a.test/page",
      """<img src="/img.png" referrerpolicy="No-Referrer">
        |<script src="/script.js" referrerpolicy="origin"></script>
        |<link rel="stylesheet" href="/style.css" referrerpolicy="unsafe-url">
        |<img src="/invalid.png" referrerpolicy="foo">
        |<embed src="/embed.swf" referrerpolicy="no-referrer">""".stripMargin.toCharArray
    ) shouldBe List(
      BasicResource(Uri.create("http://a.test/img.png"), withPolicy(ReferrerPolicy.NO_REFERRER)),
      BasicResource(Uri.create("http://a.test/script.js"), withPolicy(ReferrerPolicy.ORIGIN)),
      CssResource(Uri.create("http://a.test/style.css"), withPolicy(ReferrerPolicy.UNSAFE_URL)),
      basic("http://a.test/invalid.png"),
      basic("http://a.test/embed.swf")
    )
  }

  "parsing a page with an object and an applet" should "resolve the object data against the document, ignoring codebase, and not fetch applets, like Chrome" in {
    embeddedResources(
      "http://a.test/page",
      """<object data="movie.swf" codebase="http://b.test/flash"></object>
        |<applet code="Main.class" archive="lib.jar, app.jar" codebase="http://b.test/applets/"></applet>
        |<applet></applet>
        |<img src="http://a.test/after.png">""".stripMargin.toCharArray
    ) shouldBe List(
      basic("http://a.test/movie.swf"),
      basic("http://a.test/after.png")
    )
  }
}
