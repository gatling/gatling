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

package io.gatling.http.client.referrer;

import static io.netty.handler.codec.http.HttpHeaderNames.ORIGIN;
import static io.netty.handler.codec.http.HttpHeaderNames.REFERER;
import static org.junit.jupiter.api.Assertions.*;

import io.gatling.http.client.Request;
import io.gatling.http.client.RequestBuilder;
import io.gatling.http.client.uri.Uri;
import io.netty.handler.codec.http.HttpMethod;
import org.junit.jupiter.api.Test;

// expectations observed with Chrome 158, with form submissions
class ReferrerTest {

  private static final Uri PAGE = Uri.create("https://a.test:8443/page?id=0");
  private static final String FULL = "https://a.test:8443/page?id=0";
  private static final String ORIGIN_ONLY = "https://a.test:8443/";
  private static final String SERIALIZED_ORIGIN = "https://a.test:8443";

  private static Referrer pageReferrer(ReferrerPolicy policy) {
    return Referrer.forDocument(PAGE, policy);
  }

  private static String referer(Referrer resolved) {
    return resolved.getReferrer() == null ? null : resolved.getReferrer().toUrl();
  }

  // the referrer as sent to the last URL of the chain, the redirects not changing the policy
  private static Referrer chain(Referrer referrer, String... urls) {
    Uri from = Uri.create(urls[0]);
    Referrer resolved = referrer.resolve(from);
    for (int i = 1; i < urls.length; i++) {
      Uri to = Uri.create(urls[i]);
      resolved = resolved.redirect(from, to, null).resolve(to);
      from = to;
    }
    return resolved;
  }

  @Test
  void sameOriginRedirectKeepsRefererAndOrigin() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.DEFAULT),
            "https://a.test:8443/redirect",
            "https://a.test:8443/x");
    assertEquals(FULL, referer(resolved));
    assertEquals(SERIALIZED_ORIGIN, resolved.getOrigin());
  }

  @Test
  void crossOriginRedirectReducesRefererAndNullsOrigin() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.DEFAULT),
            "https://a.test:8443/redirect",
            "https://b.test:8443/x");
    assertEquals(ORIGIN_ONLY, referer(resolved));
    assertEquals(ReferrerPolicy.NULL_ORIGIN, resolved.getOrigin());
  }

  @Test
  void redirectBackToTheSameOriginDoesNotRestoreRefererNorOrigin() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.DEFAULT),
            "https://a.test:8443/redirect",
            "https://b.test:8443/redirect",
            "https://a.test:8443/x");
    assertEquals(ORIGIN_ONLY, referer(resolved));
    assertEquals(ReferrerPolicy.NULL_ORIGIN, resolved.getOrigin());
  }

  @Test
  void redirectWithinTheCrossOriginKeepsOrigin() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.DEFAULT),
            "https://b.test:8443/redirect",
            "https://b.test:8443/x");
    assertEquals(ORIGIN_ONLY, referer(resolved));
    assertEquals(SERIALIZED_ORIGIN, resolved.getOrigin());
  }

  @Test
  void redirectFromTheCrossOriginToAThirdOneNullsOrigin() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.DEFAULT),
            "https://b.test:8443/redirect",
            "https://c.test:8443/x");
    assertEquals(ReferrerPolicy.NULL_ORIGIN, resolved.getOrigin());
  }

  @Test
  void redirectPolicyAppliesToTheRefererButNotToTheOrigin() {
    Uri redirect = Uri.create("https://a.test:8443/redirect");
    Uri target = Uri.create("https://a.test:8443/x");
    Referrer resolved =
        pageReferrer(ReferrerPolicy.DEFAULT)
            .resolve(redirect)
            .redirect(redirect, target, ReferrerPolicy.NO_REFERRER)
            .resolve(target);
    assertNull(resolved.getReferrer());
    assertEquals(SERIALIZED_ORIGIN, resolved.getOrigin());
  }

  @Test
  void redirectPolicyCanNotRestoreTheFullReferer() {
    Uri redirect = Uri.create("https://a.test:8443/redirect");
    Uri target = Uri.create("https://b.test:8443/x");
    Referrer resolved =
        pageReferrer(ReferrerPolicy.ORIGIN)
            .resolve(redirect)
            .redirect(redirect, target, ReferrerPolicy.UNSAFE_URL)
            .resolve(target);
    assertEquals(ORIGIN_ONLY, referer(resolved));
  }

  @Test
  void redirectPolicyKeepsTheFullRefererIfStillThere() {
    Uri redirect = Uri.create("https://a.test:8443/redirect");
    Uri target = Uri.create("https://b.test:8443/x");
    Referrer resolved =
        pageReferrer(ReferrerPolicy.DEFAULT)
            .resolve(redirect)
            .redirect(redirect, target, ReferrerPolicy.UNSAFE_URL)
            .resolve(target);
    assertEquals(FULL, referer(resolved));
  }

  @Test
  void noRefererMeansNoRefererForTheNextHops() {
    Referrer resolved =
        chain(
            pageReferrer(ReferrerPolicy.SAME_ORIGIN),
            "https://b.test:8443/redirect",
            "https://a.test:8443/x");
    assertNull(resolved.getReferrer());
  }

  private static Request build(HttpMethod method, String url, Referrer referrer) {
    return new RequestBuilder("request", method, Uri.create(url), null)
        .setAutoOrigin(true)
        .setReferrer(referrer)
        .build();
  }

  @Test
  void requestBuilderSetsRefererAndOrigin() {
    Request request =
        build(HttpMethod.POST, "https://b.test:8443/x", pageReferrer(ReferrerPolicy.DEFAULT));
    assertEquals(ORIGIN_ONLY, request.getHeaders().get(REFERER));
    assertEquals(SERIALIZED_ORIGIN, request.getHeaders().get(ORIGIN));
    assertEquals(ORIGIN_ONLY, request.getReferrer().getReferrer().toUrl());
    assertEquals(SERIALIZED_ORIGIN, request.getReferrer().getOrigin());
  }

  @Test
  void requestBuilderSetsNullOriginWithoutReferer() {
    Request request =
        build(HttpMethod.POST, "https://a.test:8443/x", pageReferrer(ReferrerPolicy.NO_REFERRER));
    assertFalse(request.getHeaders().contains(REFERER));
    assertEquals(ReferrerPolicy.NULL_ORIGIN, request.getHeaders().get(ORIGIN));
  }

  @Test
  void requestBuilderSetsNoOriginOnGet() {
    Request request =
        build(HttpMethod.GET, "https://b.test:8443/x", pageReferrer(ReferrerPolicy.DEFAULT));
    assertEquals(ORIGIN_ONLY, request.getHeaders().get(REFERER));
    assertFalse(request.getHeaders().contains(ORIGIN));
  }

  @Test
  void webSocketHandshakeHasNoRefererButTheDocumentOriginWhateverThePolicy() {
    Request request =
        build(HttpMethod.GET, "wss://b.test:8443/ws", pageReferrer(ReferrerPolicy.UNSAFE_URL));
    assertFalse(request.getHeaders().contains(REFERER));
    assertEquals(SERIALIZED_ORIGIN, request.getHeaders().get(ORIGIN));

    request =
        build(HttpMethod.GET, "wss://a.test:8443/ws", pageReferrer(ReferrerPolicy.NO_REFERRER));
    assertFalse(request.getHeaders().contains(REFERER));
    assertEquals(SERIALIZED_ORIGIN, request.getHeaders().get(ORIGIN));
  }

  @Test
  void requestBuilderDoesNotOverrideExplicitHeaders() {
    Request request =
        new RequestBuilder("request", HttpMethod.POST, Uri.create("https://b.test:8443/x"), null)
            .addHeader(REFERER, "https://explicit.test/page")
            .addHeader(ORIGIN, "https://explicit.test")
            .setAutoOrigin(true)
            .setReferrer(pageReferrer(ReferrerPolicy.DEFAULT))
            .build();
    assertEquals("https://explicit.test/page", request.getHeaders().get(REFERER));
    assertEquals("https://explicit.test", request.getHeaders().get(ORIGIN));
  }

  @Test
  void requestBuilderStillDerivesOriginFromAnExplicitRefererWithoutReferrer() {
    Request request =
        new RequestBuilder("request", HttpMethod.POST, Uri.create("https://b.test:8443/x"), null)
            .addHeader(REFERER, "https://explicit.test/page")
            .setAutoOrigin(true)
            .build();
    assertEquals("https://explicit.test", request.getHeaders().get(ORIGIN));
    assertNull(request.getReferrer());
  }
}
