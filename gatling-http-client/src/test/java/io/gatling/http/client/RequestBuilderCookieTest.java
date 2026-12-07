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

package io.gatling.http.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.gatling.http.client.uri.Uri;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.DefaultCookie;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestBuilderCookieTest {

  private static Request build(HttpHeaders headers, List<Cookie> storedCookies) {
    return new RequestBuilder("test", HttpMethod.GET, Uri.create("https://gatling.io/foo"), null)
        .setHeaders(headers)
        .setCookies(storedCookies)
        .build();
  }

  @Test
  void sendsTheStoredCookiesWhenTheUserSetNoCookieHeader() {
    Request request =
        build(new DefaultHttpHeaders(), Arrays.asList(new DefaultCookie("stored", "value")));

    assertEquals("stored=value", request.getHeaders().get(HttpHeaderNames.COOKIE));
    assertNull(request.getUserCookieHeader());
  }

  @Test
  void sendsTheUserCookieHeaderWhenNoCookieIsStored() {
    Request request =
        build(
            new DefaultHttpHeaders().add(HttpHeaderNames.COOKIE, "user=value"),
            Collections.emptyList());

    assertEquals("user=value", request.getHeaders().get(HttpHeaderNames.COOKIE));
    assertEquals("user=value", request.getUserCookieHeader());
  }

  @Test
  void mergesTheUserCookieHeaderWithTheStoredCookiesInOneHeaderTheUserWinningOnNames() {
    Request request =
        build(
            new DefaultHttpHeaders()
                .add(HttpHeaderNames.COOKIE, "user=value; overridden=user")
                .add(HttpHeaderNames.COOKIE, "user2=value"),
            Arrays.asList(
                new DefaultCookie("stored", "value"), new DefaultCookie("overridden", "stored")));

    assertEquals(
        Collections.singletonList("user=value; overridden=user; user2=value; stored=value"),
        request.getHeaders().getAll(HttpHeaderNames.COOKIE));
    assertEquals("user=value; overridden=user; user2=value", request.getUserCookieHeader());
  }

  @Test
  void keepsTheUserCookieHeaderAsIsWhenItOverridesAllTheStoredCookies() {
    Request request =
        build(
            new DefaultHttpHeaders().add(HttpHeaderNames.COOKIE, "overridden=user"),
            Arrays.asList(new DefaultCookie("overridden", "stored")));

    assertEquals("overridden=user", request.getHeaders().get(HttpHeaderNames.COOKIE));
  }
}
