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

package io.gatling.javaapi.http;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.*;
import static java.nio.charset.StandardCharsets.UTF_8;

import io.gatling.javaapi.core.*;
import io.netty.handler.codec.http.HttpHeaderNames;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.security.KeyStore;
import java.time.Duration;
import java.util.AbstractMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.net.ssl.KeyManagerFactory;
import jodd.lagarto.dom.Node;

public class HttpJavaCompileTest extends Simulation {

  HttpProtocolBuilder httpProtocol =
      http.baseUrl("url")
          .baseUrls("url1", "urls2")
          .baseUrls(List.of("url"))
          .warmUp("url")
          .disableWarmUp()
          .shareConnections()
          .localAddress("127.0.0.1")
          .localAddresses("127.0.0.1", "127.0.0.2")
          .localAddresses(List.of("127.0.0.1"))
          .useAllLocalAddresses()
          .useAllLocalAddressesMatching("pattern")
          .maxConnectionsPerHost(1)
          .perUserKeyManagerFactory(
              userId -> {
                try {
                  KeyStore keyStore = KeyStore.getInstance("PKCS12");
                  try (InputStream is =
                      getClass()
                          .getClassLoader()
                          .getResourceAsStream("keys/pk-" + userId + ".p12")) {
                    keyStore.load(is, null);
                  }
                  KeyManagerFactory kmf =
                      KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                  kmf.init(keyStore, null);
                  return kmf;
                } catch (Exception e) {
                  throw new RuntimeException(e);
                }
              })
          .perUserKeyManagerFactory("keys/multi-alias.p12", "password")
          .perUserKeyManagerFactory("keys/multi-alias.p12")
          .disableAutoReferer()
          .disableAutoOrigin()
          .disableCaching()
          .enableCors()
          .credentials(Credentials.SAME_ORIGIN)
          .header("name", "value")
          .header("name", session -> "value")
          .headers(Map.of("key", "value"))
          .acceptHeader("value")
          .acceptHeader(session -> "value")
          .acceptCharsetHeader("value")
          .acceptCharsetHeader(session -> "value")
          .acceptEncodingHeader("value")
          .acceptEncodingHeader(session -> "value")
          .acceptLanguageHeader("value")
          .acceptEncodingHeader(session -> "value")
          .acceptLanguageHeader("value")
          .acceptLanguageHeader(session -> "value")
          .authorizationHeader("value")
          .authorizationHeader(session -> "value")
          .connectionHeader("value")
          .connectionHeader(session -> "value")
          .contentTypeHeader("value")
          .contentTypeHeader(session -> "value")
          .doNotTrackHeader("value")
          .doNotTrackHeader(session -> "value")
          .originHeader("value")
          .originHeader(session -> "value")
          .userAgentHeader("value")
          .userAgentHeader(session -> "value")
          .upgradeInsecureRequestsHeader("value")
          .upgradeInsecureRequestsHeader(session -> "value")
          .basicAuth("username", "password")
          .basicAuth("username", session -> "password")
          .basicAuth(session -> "username", "password")
          .basicAuth(session -> "username", session -> "password")
          .digestAuth(session -> "username", "password")
          .digestAuth(session -> "username", session -> "password")
          .silentResources()
          .silentUri("regex")
          .disableUrlEncoding()
          .sign(request -> request)
          .sign((request, session) -> request)
          .signWithOAuth1("consumerKey", "clientSharedSecret", "token", "tokenSecret")
          .signWithOAuth1(
              session -> "consumerKey",
              session -> "clientSharedSecret",
              session -> "token",
              session -> "tokenSecret")
          .enableHttp2()
          .http2PriorKnowledge(Map.of("host", true))
          .http2StreamWindowSize(1024 * 1024)
          .http2ConnectionWindowSize(10 * 1024 * 1024)
          .disableFollowRedirect()
          .maxRedirects(1)
          .strict302Handling()
          .redirectNamingStrategy(
              (uri, originalRequestName, redirectCount) ->
                  originalRequestName + " Redirect " + redirectCount)
          .transformResponse((response, session) -> response)
          .inferHtmlResources()
          .inferHtmlResources(AllowList("allow"))
          .inferHtmlResources(DenyList("deny"))
          .inferHtmlResources(AllowList("allow"), DenyList("deny"))
          .nameInferredHtmlResourcesAfterUrlTail()
          .nameInferredHtmlResourcesAfterAbsoluteUrl()
          .nameInferredHtmlResourcesAfterRelativeUrl()
          .nameInferredHtmlResourcesAfterPath()
          .nameInferredHtmlResourcesAfterLastPathElement()
          .nameInferredHtmlResources(uri -> "foo")
          .proxy(Proxy("172.31.76.106", 8080))
          .proxy(Proxy("172.31.76.106", 8080).credentials("username", "password"))
          .proxy(Proxy("172.31.76.106", 8080).http())
          .proxy(Proxy("172.31.76.106", 8080).https())
          .proxy(Proxy("172.31.76.106", 8080).socks4())
          .proxy(Proxy("172.31.76.106", 8080).socks5())
          .proxy(Proxy("172.31.76.106", 8080).connectHeader("foo", "#{bar}"))
          .proxy(Proxy("172.31.76.106", 8080).connectHeaders(Map.of("foo", "#{bar}")))
          .noProxyFor("host1", "host2")
          .proxyProtocolSourceIpV4Address("#{proxyProtocolSourceIpV4Address}")
          .proxyProtocolSourceIpV6Address("#{proxyProtocolSourceIpV6Address}")
          .asyncNameResolution("dnsServer1", "dnsServer2")
          .asyncNameResolution(new InetSocketAddress[] {null})
          .perUserNameResolution()
          .check(
              bodyBytes(),
              bodyBytes().is("foo".getBytes(UTF_8)),
              bodyBytes().is(RawFileBody("foo")),
              bodyBytes().saveAs("key"),
              bodyBytes().find().is("foo".getBytes(UTF_8)),
              bodyLength().gt(1),
              bodyString().transform(String::length).lt(100000),
              bodyString().is(StringBody("foo")),
              bodyStream(),
              regex("pattern").findAll(),
              regex("pattern").captureGroups(2).is(Arrays.asList("foo", "bar")),
              regex("pattern").findRandom(),
              regex("pattern").findRandom(2),
              regex("pattern").findRandom(2, true),
              regex("pattern").saveAs("key"),
              regex(session -> "pattern").saveAs("key"),
              substring("foo").is(1),
              substring(session -> "foo").is(1),
              xpath("//foo"),
              xpath("//foo", Map.of()),
              xpath(session -> "//foo"),
              xpath(session -> "//foo", Map.of()),
              css("selector"),
              css("selector", "attribute"),
              css(session -> "selector"),
              css(session -> "selector", "attribute"),
              form("#form"),
              form(session -> "#form"),
              jsonPath("$..foo"),
              jsonPath("$..foo").ofBoolean(),
              jsonPath("$..foo").ofInt(),
              jsonPath("$..foo").ofLong(),
              jsonPath("$..foo").ofDouble(),
              jsonPath("$..foo").ofList(),
              jsonPath("$..foo").ofMap(),
              jsonPath("$..foo").ofObject(),
              jsonPath(session -> "$..foo").withDefault(session -> "foo"),
              jsonPath("$..foo"),
              jsonpJsonPath("$..foo"),
              jsonpJsonPath("$..foo").ofBoolean(),
              jsonpJsonPath("$..foo").ofInt(),
              jsonpJsonPath("$..foo").ofLong(),
              jsonpJsonPath("$..foo").ofDouble(),
              jsonpJsonPath("$..foo").ofList(),
              jsonpJsonPath("$..foo").ofMap(),
              jsonpJsonPath("$..foo").ofObject(),
              jsonpJsonPath(session -> "$..foo"),
              jmesPath("foo"),
              jmesPath("foo").ofBoolean(),
              jmesPath("foo").ofInt(),
              jmesPath("foo").ofLong(),
              jmesPath("foo").ofDouble(),
              jmesPath("foo").ofList(),
              jmesPath("foo").ofMap(),
              jmesPath("foo").ofObject(),
              jmesPath(session -> "foo"),
              jsonpJmesPath("foo"),
              jsonpJmesPath("foo").ofBoolean(),
              jsonpJmesPath("foo").ofInt(),
              jsonpJmesPath("foo").ofLong(),
              jsonpJmesPath("foo").ofDouble(),
              jsonpJmesPath("foo").ofList(),
              jsonpJmesPath("foo").ofMap(),
              jsonpJmesPath("foo").ofObject(),
              jsonpJmesPath(session -> "$..foo"),
              md5().find().isEL("XXXXX"),
              sha1().find().isEL("XXXXX"),
              responseTimeInMillis().find().is(100),
              md5().find().is("XXXXX"),
              sha1().find().is("XXXXX"),
              responseTimeInMillis().find().is(100),
              status().is(200),
              currentLocation().is("url"),
              currentLocationRegex("pattern"),
              currentLocationRegex(session -> "pattern"),
              header("name"),
              header(HttpHeaderNames.CONTENT_TYPE),
              header(session -> HttpHeaderNames.CONTENT_TYPE),
              headerRegex("name", "pattern"),
              headerRegex(HttpHeaderNames.CONTENT_TYPE, "pattern"),
              headerRegex(session -> HttpHeaderNames.CONTENT_TYPE, "pattern"),
              headerRegex("name", session -> "pattern"),
              headerRegex(HttpHeaderNames.CONTENT_TYPE, session -> "pattern"),
              headerRegex(session -> HttpHeaderNames.CONTENT_TYPE, session -> "pattern"),
              rawHeadersRegex("pattern").notExists(),
              rawHeadersRegex(session -> "pattern").captureGroups(2))
          .checkIf("#{bool}")
          .then(jsonPath("$..foo"))
          .checkIf("#{bool}")
          .then(jsonPath("$..foo"), jsonPath("$..foo"))
          .checkIf((response, session) -> true)
          .then(jsonPath("$..foo"))
          .postCheck(session -> session.set("bar", 1));

  ScenarioBuilder scn =
      scenario("scenario")
          .exec(
              http("name")
                  .get("url")
                  .queryParam("key", "value")
                  .queryParam(session -> "key", "value")
                  .queryParam("key", session -> "value")
                  .queryParam(session -> "key", session -> "value")
                  .queryParam("key", 1)
                  .queryParam(session -> "key", 1)
                  .queryParam("key", session -> 1)
                  .queryParam(session -> "key", session -> 1)
                  .multivaluedQueryParam("key", List.of(1))
                  .multivaluedQueryParam(session -> "key", List.of(1))
                  .multivaluedQueryParam("key", session -> List.of(1))
                  .multivaluedQueryParam(session -> "key", session -> List.of(1))
                  .queryParamSeq(List.of(new AbstractMap.SimpleImmutableEntry<>("foo", "bar")))
                  .queryParamSeq(
                      session -> List.of(new AbstractMap.SimpleImmutableEntry<>("foo", "bar")))
                  .queryParamMap(Map.of("key", "value"))
                  .queryParamMap(session -> Map.of("key", "value"))
                  .header("key", "value")
                  .header("key", session -> "value")
                  .headers(Map.of("key", "value"))
                  .ignoreProtocolHeaders()
                  .asJson()
                  .asXml()
                  .basicAuth("username", "password")
                  .basicAuth("username", session -> "password")
                  .basicAuth(session -> "username", "password")
                  .basicAuth(session -> "username", session -> "password")
                  .digestAuth("username", "password")
                  .digestAuth("username", session -> "password")
                  .digestAuth(session -> "username", "password")
                  .digestAuth(session -> "username", session -> "password")
                  .disableUrlEncoding()
                  .sign(request -> request)
                  .sign((request, session) -> request)
                  .signWithOAuth1("consumerKey", "clientSharedSecret", "token", "tokenSecret")
                  .signWithOAuth1(
                      session -> "consumerKey",
                      session -> "clientSharedSecret",
                      session -> "token",
                      session -> "tokenSecret")
                  .ignoreProtocolSignatureCalculators()
                  .ignoreProtocolAuth()
                  .ignoreProtocolChecks()
                  .silent()
                  .notSilent()
                  .disableFollowRedirect()
                  .enableFollowRedirect()
                  .credentials(Credentials.INCLUDE)
                  .disableCors()
                  .transformResponse((response, session) -> response)
                  .body(StringBody("static #{dynamic} static"))
                  .resources(http("name").get("url"), http("name").get("url"))
                  .asMultipartForm()
                  .asFormUrlEncoded()
                  .formParam("key", "value")
                  .multivaluedFormParam("key", List.of(1))
                  .multivaluedFormParam(session -> "key", List.of(1))
                  .multivaluedFormParam("key", "#{values}")
                  .multivaluedFormParam(session -> "key", "#{values}")
                  .multivaluedFormParam("key", session -> List.of(1))
                  .multivaluedFormParam(session -> "key", session -> List.of(1))
                  .formParam(session -> "key", "value")
                  .formParam("key", session -> "value")
                  .formParam(session -> "key", session -> "value")
                  .formParam("key", 1)
                  .formParam(session -> "key", 1)
                  .formParam("key", session -> 1)
                  .formParam(session -> "key", session -> 1)
                  .multivaluedFormParam("key", List.of(1))
                  .multivaluedFormParam(session -> "key", List.of(1))
                  .multivaluedFormParam("key", session -> List.of(1))
                  .multivaluedFormParam(session -> "key", session -> List.of(1))
                  .formParamSeq(List.of(new AbstractMap.SimpleImmutableEntry<>("foo", "bar")))
                  .formParamSeq(
                      session -> List.of(new AbstractMap.SimpleImmutableEntry<>("foo", "bar")))
                  .formParamMap(Map.of("key", "value"))
                  .formParamMap(session -> Map.of("key", "value"))
                  .formParamMap(Map.of("key", List.of("v1", "v2")))
                  .formParamMap(session -> Map.of("key", List.of("v1", "v2")))
                  .form("#{key}")
                  .form(session -> Map.of("key", "value"))
                  .formUpload("name", "filePath")
                  .formUpload(session -> "name", "filePath")
                  .formUpload("name", session -> "filePath")
                  .bodyPart(RawFileBodyPart("name", "path"))
                  .bodyPart(ElFileBodyPart("name", "path"))
                  .bodyPart(ElFileBodyPart("name", "path").contentType("foo"))
                  .bodyPart(PebbleFileBodyPart("name", "path"))
                  .bodyPart(PebbleStringBodyPart("name", "somePebbleString"))
                  .bodyParts(RawFileBodyPart("name1", "path1"), RawFileBodyPart("name2", "path2"))
                  .formUpload(session -> "name", session -> "filePath")
                  .requestTimeout(1)
                  .requestTimeout(Duration.ofSeconds(1)))
          .exec(http("name").get(session -> "url"))
          .exec(http("name").query("url"))
          .exec(http("name").query(session -> "url"))
          .exec(http("name").put("url"))
          .exec(http("name").put(session -> "url"))
          .exec(http("name").post("url"))
          .exec(http("name").post(session -> "url"))
          .exec(http("name").patch("url"))
          .exec(http("name").patch(session -> "url"))
          .exec(http("name").head("url"))
          .exec(http("name").head(session -> "url"))
          .exec(http("name").delete("url"))
          .exec(http("name").delete(session -> "url"))
          .exec(http("name").options("url"))
          .exec(http("name").options(session -> "url"))
          .exec(http("name").httpRequest("JSON", "url"))
          .exec(http("name").httpRequest("JSON", session -> "url"))
          // httpConcurrentRequests
          .exec(httpConcurrentRequests(http("Request1").post("/"), http("Request2").get("/")))
          // check
          .exec(
              http("Request")
                  .get("/")
                  .check(
                      status()
                          .in(IntStream.range(200, 211).boxed().collect(Collectors.toList()))
                          .saveAs("blablaParam"),
                      status().in(200, 210).saveAs("blablaParam"),
                      status().in(List.of(200, 304)).saveAs("blablaParam"),
                      header("HEADER").is("BAR"),
                      headerRegex("location", ".*&id_token=(.*)&state=.*").find().exists(),
                      headerRegex("location", ".*&id_token=(.*)&state=.*").is("BAR"),
                      headerRegex("location", ".*&id_token=(.*)&state=.*").captureGroups(2),
                      currentLocation().is("https://gatling.io"),
                      currentLocationRegex("code=(.+)&"),
                      currentLocationRegex("foo").find().exists(),
                      bodyBytes().is(new byte[] {1, 1, 1, 1, 1}),
                      bodyBytes().is(RawFileBody("foobar.txt")),
                      bodyLength().lte(100000),
                      bodyStream().transform(is -> "").saveAs("foo"),
                      bodyString().is("foo"),
                      bodyString().is(ElFileBody("foobar.txt")),
                      css(".foo"),
                      css("#foo", "href"),
                      css(".foo").ofNode().count().is(1),
                      css(".foo").notExists(),
                      css("#foo").ofNode().transform(Node::getNodeName),
                      css(".foo").findRandom().is("some text"),
                      css(".foo").findRandom(5).is(List.of("some text")),
                      jsonPath("//foo/bar[2]/baz"),
                      jsonPath("$..foo").is("bar"),
                      jsonPath("$..foo").ofString().is("bar"),
                      jsonPath("$..foo").ofInt().is(1),
                      jsonPath("$..foo").ofList().is(List.of("foo")),
                      jsonPath("$..foo").ofMap().is(Map.of("foo", 1)),
                      jsonPath("$..foo.bar[2].baz").transform(s -> s + "foo"),
                      jsonPath("$..foo.bar[2].baz")
                          .transformWithSession((string, session) -> string + "foo"),
                      jsonPath("$..foo.bar[2].baz").withDefault(s -> "foo"),
                      jsonPath("$..foo")
                          .ofInt()
                          .verify(
                              "positive",
                              (i, session) ->
                                  i != null && i > 0 ? null : "expected a positive int"),
                      jsonpJsonPath("$..foo").is("bar"),
                      jmesPath("[].friends[].name"),
                      jmesPath("[].friends[].name").is("bar"),
                      jmesPath("[].friends[].name").ofString().is("bar"),
                      jmesPath("[].friends[].name").ofInt().is(1),
                      jmesPath("[].friends[].name").ofList().is(List.of("foo")),
                      jmesPath("[].friends[].name").ofMap().is(Map.of("foo", 1)),
                      jsonpJmesPath("foo").is("bar"),
                      regex("<input id=\"text1\" type=\"text\" value=\"aaaa\" />")
                          .optional()
                          .saveAs("var1"),
                      regex("<input id=\"text1\" type=\"text\" value=\"aaaa\" />").count().is(1),
                      regex("<input id=\"text1\" type=\"text\" value=\"aaaa\" />").notExists(),
                      regex("pattern").allCaptureGroups(),
                      substring("foo").exists(),
                      xpath("//input[@id='text1']/@value"),
                      xpath("//input[@id='text1']/@value").find(),
                      xpath("//input[@id='text1']/@value").find().exists(),
                      xpath("//input[@id='text1']/@value").find().is("expected"),
                      xpath("//input[@id='text1']/@value").find().exists().saveAs("key"),
                      xpath("//input[@id='text1']/@value").saveAs("key"),
                      xpath("//input[@id='text1']/@value").findAll(),
                      xpath("//input[@id='text1']/@value").count(),
                      xpath("//input[@id='text1']/@value").name("This is a check"),
                      xpath("//input[@value='#{aaaa_value}']/@id")
                          .name("foo")
                          .saveAs("sessionParam"),
                      xpath("//input[@value='aaaa']/@id").not("param"),
                      xpath("//input[@id='#{aaaa_value}']/@value").notExists(),
                      xpath("//input[@id='text1']/@value").is("aaaa").saveAs("test2"),
                      md5().is("0xA59E79AB53EEF2883D72B8F8398C9AC3"),
                      sha1().is("0xA59E79AB53EEF2883D72B8F8398C9AC3"),
                      responseTimeInMillis().lt(1000),
                      bodyString().is("foo").logActualValueInError(false))
                  .checkIf("#{bool}")
                  .then(jsonPath("$..foo"), jsonPath("$..foo"))
                  .postCheck(
                      session -> {
                        if (!session.contains("foo")) {
                          throw new IllegalStateException("foo is missing");
                        }
                        return session.set("bar", 1);
                      }))
          // processRequestBody
          .exec(
              http("Request")
                  .post("/things")
                  .body(StringBody("FOO#{BAR}BAZ"))
                  .processRequestBody(Function.identity()))
          .exec(
              http("Request")
                  .post("/things")
                  .body(ByteArrayBody("#{bytes}"))
                  .processRequestBody(gzipBody))
          // proxy
          .exec(http("Request").head("/").proxy(Proxy("172.31.76.106", 8080).https()))
          .exec(http("Request").head("/").proxy(Proxy("172.31.76.106", 8080).socks4()))
          .exec(http("Request").head("/").proxy(Proxy("172.31.76.106", 8080).socks5()))
          // polling
          .exec(poll().every(10).exec(http("poll").get("/foo")))
          .exec(poll().pollerName("poll").every(10).exec(http("poll").get("/foo")))
          .exec(poll().pollerName("poll").stop())
          .exec(poll().stop())
          // addCookie
          .exec(addCookie(Cookie("foo", "bar").withDomain("foo.com")))
          // getCookieValue
          .exec(getCookieValue(CookieKey("foo").withDomain("foo.com").saveAs("newName")))
          // flushSessionCookies
          .exec(flushSessionCookies())
          // flushCookieJar
          .exec(flushCookieJar())
          // flushHttpCache
          .exec(flushHttpCache())
          // feeder
          .feed(sitemap("file"));

  {
    setUp(scn.injectOpen(atOnceUsers(1)).protocols(httpProtocol)).protocols(httpProtocol);
  }
}
