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

import io.gatling.http.client.body.RequestBody;
import io.gatling.http.client.proxy.ProxyServer;
import io.gatling.http.client.realm.Realm;
import io.gatling.http.client.referrer.Referrer;
import io.gatling.http.client.resolver.InetAddressNameResolver;
import io.gatling.http.client.uri.Uri;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.cookie.Cookie;
import java.util.List;
import java.util.function.Function;

public final class Request {

  private final String name;
  private final HttpMethod method;
  private final Uri uri;
  private final HttpHeaders headers;
  private final List<Cookie> cookies;
  // the Cookie header the user set, before the stored cookies were merged into it
  private final String userCookieHeader;
  private final RequestBody body;
  private final long requestTimeout;
  private final boolean autoOrigin;
  private final LocalAddresses localAddresses;
  private final Realm realm;
  private final ProxyServer proxyServer;
  private final String proxyProtocolSourceIpV4Address;
  private final String proxyProtocolSourceIpV6Address;
  private final Function<Request, Request> signatureCalculator;
  private final InetAddressNameResolver nameResolver;
  private final boolean http2Enabled;
  private final Http2PriorKnowledge http2PriorKnowledge;
  private final Http2FlowControlWindows http2FlowControlWindows;
  private final String wsSubprotocol;
  private final Referrer referrer;

  public Request(
      String name,
      HttpMethod method,
      Uri uri,
      HttpHeaders headers,
      List<Cookie> cookies,
      String userCookieHeader,
      RequestBody body,
      long requestTimeout,
      boolean autoOrigin,
      LocalAddresses localAddresses,
      Realm realm,
      ProxyServer proxyServer,
      String proxyProtocolSourceIpV4Address,
      String proxyProtocolSourceIpV6Address,
      Function<Request, Request> signatureCalculator,
      InetAddressNameResolver nameResolver,
      boolean http2Enabled,
      Http2PriorKnowledge http2PriorKnowledge,
      Http2FlowControlWindows http2FlowControlWindows,
      String wsSubprotocol,
      Referrer referrer) {
    this.name = name;
    this.method = method;
    this.uri = uri;
    this.headers = headers;
    this.cookies = cookies;
    this.userCookieHeader = userCookieHeader;
    this.body = body;
    this.requestTimeout = requestTimeout;
    this.autoOrigin = autoOrigin;
    this.localAddresses = localAddresses;
    this.realm = realm;
    this.proxyServer = proxyServer;
    this.proxyProtocolSourceIpV4Address = proxyProtocolSourceIpV4Address;
    this.proxyProtocolSourceIpV6Address = proxyProtocolSourceIpV6Address;
    this.signatureCalculator = signatureCalculator;
    this.nameResolver = nameResolver;
    this.http2Enabled = http2Enabled;
    this.http2PriorKnowledge = http2PriorKnowledge;
    this.http2FlowControlWindows = http2FlowControlWindows;
    this.wsSubprotocol = wsSubprotocol;
    this.referrer = referrer;
  }

  public Request copyWithCopiedHeaders() {
    return new Request(
        this.name,
        this.method,
        this.uri,
        this.headers.copy(),
        this.cookies,
        this.userCookieHeader,
        this.body,
        this.requestTimeout,
        this.autoOrigin,
        this.localAddresses,
        this.realm,
        this.proxyServer,
        this.proxyProtocolSourceIpV4Address,
        this.proxyProtocolSourceIpV6Address,
        this.signatureCalculator,
        this.nameResolver,
        this.http2Enabled,
        this.http2PriorKnowledge,
        this.http2FlowControlWindows,
        this.wsSubprotocol,
        this.referrer);
  }

  public Request copyWithNewUri(Uri uri) {
    return new Request(
        this.name,
        this.method,
        uri,
        this.headers,
        this.cookies,
        this.userCookieHeader,
        this.body,
        this.requestTimeout,
        this.autoOrigin,
        this.localAddresses,
        this.realm,
        this.proxyServer,
        this.proxyProtocolSourceIpV4Address,
        this.proxyProtocolSourceIpV6Address,
        this.signatureCalculator,
        this.nameResolver,
        this.http2Enabled,
        this.http2PriorKnowledge,
        this.http2FlowControlWindows,
        this.wsSubprotocol,
        this.referrer);
  }

  public Request copyWithNewBody(RequestBody body) {
    return new Request(
        this.name,
        this.method,
        this.uri,
        this.headers,
        this.cookies,
        this.userCookieHeader,
        body,
        this.requestTimeout,
        this.autoOrigin,
        this.localAddresses,
        this.realm,
        this.proxyServer,
        this.proxyProtocolSourceIpV4Address,
        this.proxyProtocolSourceIpV6Address,
        this.signatureCalculator,
        this.nameResolver,
        this.http2Enabled,
        this.http2PriorKnowledge,
        this.http2FlowControlWindows,
        this.wsSubprotocol,
        this.referrer);
  }

  public Request copyWithHttp2PriorKnowledge(Http2PriorKnowledge http2PriorKnowledge) {
    return new Request(
        this.name,
        this.method,
        this.uri,
        this.headers,
        this.cookies,
        this.userCookieHeader,
        this.body,
        this.requestTimeout,
        this.autoOrigin,
        this.localAddresses,
        this.realm,
        this.proxyServer,
        this.proxyProtocolSourceIpV4Address,
        this.proxyProtocolSourceIpV6Address,
        this.signatureCalculator,
        this.nameResolver,
        this.http2Enabled,
        http2PriorKnowledge,
        this.http2FlowControlWindows,
        this.wsSubprotocol,
        this.referrer);
  }

  public String getName() {
    return name;
  }

  public HttpMethod getMethod() {
    return method;
  }

  public Uri getUri() {
    return uri;
  }

  public HttpHeaders getHeaders() {
    return headers;
  }

  public List<Cookie> getCookies() {
    return cookies;
  }

  public String getUserCookieHeader() {
    return userCookieHeader;
  }

  public RequestBody getBody() {
    return body;
  }

  public long getRequestTimeout() {
    return requestTimeout;
  }

  public boolean isAutoOrigin() {
    return autoOrigin;
  }

  public LocalAddresses getLocalAddresses() {
    return localAddresses;
  }

  public Realm getRealm() {
    return realm;
  }

  public ProxyServer getProxyServer() {
    return proxyServer;
  }

  public String getProxyProtocolSourceIpV4Address() {
    return proxyProtocolSourceIpV4Address;
  }

  public String getProxyProtocolSourceIpV6Address() {
    return proxyProtocolSourceIpV6Address;
  }

  public Function<Request, Request> getSignatureCalculator() {
    return signatureCalculator;
  }

  public InetAddressNameResolver getNameResolver() {
    return nameResolver;
  }

  public boolean isHttp2Enabled() {
    return http2Enabled;
  }

  public Http2PriorKnowledge getHttp2PriorKnowledge() {
    return http2PriorKnowledge;
  }

  public Http2FlowControlWindows getHttp2FlowControlWindows() {
    return http2FlowControlWindows;
  }

  public String getWsSubprotocol() {
    return wsSubprotocol;
  }

  /**
   * @return the referrer the Referer and Origin headers were computed from, null if they weren't
   */
  public Referrer getReferrer() {
    return referrer;
  }

  @Override
  public String toString() {
    return "Request{"
        + "method="
        + method
        + ", uri="
        + uri
        + ", headers="
        + headers
        + ", cookies="
        + cookies
        + ", body="
        + body
        + ", requestTimeout="
        + requestTimeout
        + ", localAddresses="
        + localAddresses
        + ", realm="
        + realm
        + ", proxyServer="
        + proxyServer
        + ", proxyProtocolSourceIpV4Address="
        + proxyProtocolSourceIpV4Address
        + ", proxyProtocolSourceIpV6Address="
        + proxyProtocolSourceIpV6Address
        + ", signatureCalculator="
        + signatureCalculator
        + ", nameResolver="
        + nameResolver
        + ", http2Enabled="
        + http2Enabled
        + ", http2PriorKnowledge="
        + http2PriorKnowledge
        + ", http2FlowControlWindows="
        + http2FlowControlWindows
        + ", wsSubprotocol="
        + wsSubprotocol
        + ", referrer="
        + referrer
        + '}';
  }
}
