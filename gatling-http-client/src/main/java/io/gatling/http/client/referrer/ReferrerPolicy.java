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

import io.gatling.http.client.uri.Uri;
import io.netty.util.AsciiString;
import java.util.List;
import java.util.Locale;

/**
 * https://w3c.github.io/webappsec-referrer-policy/, as Chrome implements it: a request is a
 * downgrade when its referrer's scheme is secure (https or wss) and its target's scheme isn't, even
 * for a target the spec considers potentially trustworthy, such as http://localhost.
 */
public enum ReferrerPolicy {
  NO_REFERRER("no-referrer"),
  NO_REFERRER_WHEN_DOWNGRADE("no-referrer-when-downgrade"),
  SAME_ORIGIN("same-origin"),
  ORIGIN("origin"),
  STRICT_ORIGIN("strict-origin"),
  ORIGIN_WHEN_CROSS_ORIGIN("origin-when-cross-origin"),
  STRICT_ORIGIN_WHEN_CROSS_ORIGIN("strict-origin-when-cross-origin"),
  UNSAFE_URL("unsafe-url");

  public static final AsciiString REFERRER_POLICY = AsciiString.cached("referrer-policy");

  /** The policy browsers apply when the document doesn't define a valid one. */
  public static final ReferrerPolicy DEFAULT = STRICT_ORIGIN_WHEN_CROSS_ORIGIN;

  public static final String NULL_ORIGIN = "null";

  // https://w3c.github.io/webappsec-referrer-policy/#strip-url
  private static final int MAX_REFERRER_LENGTH = 4096;

  private final String token;

  ReferrerPolicy(String token) {
    this.token = token;
  }

  public String getToken() {
    return token;
  }

  private static ReferrerPolicy fromToken(String token) {
    String lowerCaseToken = token.trim().toLowerCase(Locale.ROOT);
    for (ReferrerPolicy policy : values()) {
      if (policy.token.equals(lowerCaseToken)) {
        return policy;
      }
    }
    return null;
  }

  /**
   * https://w3c.github.io/webappsec-referrer-policy/#parse-referrer-policy-from-header: the last
   * valid token wins, unknown tokens are ignored, and tokens are matched case-insensitively, like
   * Chrome.
   *
   * @param headerValues the values of the Referrer-Policy response headers
   * @return the policy, or null if the headers don't define a valid one
   */
  public static ReferrerPolicy parse(List<String> headerValues) {
    ReferrerPolicy policy = null;
    for (String headerValue : headerValues) {
      for (String token : headerValue.split(",")) {
        ReferrerPolicy parsed = fromToken(token);
        if (parsed != null) {
          policy = parsed;
        }
      }
    }
    return policy;
  }

  private static ReferrerPolicy fromExactToken(String token) {
    for (ReferrerPolicy policy : values()) {
      if (policy.token.equals(token)) {
        return policy;
      }
    }
    return null;
  }

  /**
   * https://html.spec.whatwg.org/multipage/urls-and-fetching.html#referrer-policy-attribute: an
   * enumerated attribute, matched ASCII case-insensitively, an invalid value meaning the document's
   * policy
   *
   * @param value the value of a referrerpolicy attribute
   * @return the policy, or null if the value isn't a valid one
   */
  public static ReferrerPolicy fromAttribute(String value) {
    return fromExactToken(value.toLowerCase(Locale.ROOT));
  }

  /**
   * https://html.spec.whatwg.org/multipage/semantics.html#meta-referrer: the content is matched
   * ASCII case-insensitively, the legacy keywords are supported, and an invalid value, such as a
   * list of tokens, is ignored, like Chrome
   *
   * @param content the content attribute of a meta element named referrer
   * @return the policy, or null if the content isn't a valid one
   */
  public static ReferrerPolicy fromMetaContent(String content) {
    String value = content.toLowerCase(Locale.ROOT);
    switch (value) {
      case "never":
        return NO_REFERRER;
      case "default":
        return STRICT_ORIGIN_WHEN_CROSS_ORIGIN;
      case "always":
        return UNSAFE_URL;
      case "origin-when-crossorigin":
        return ORIGIN_WHEN_CROSS_ORIGIN;
      default:
        return fromExactToken(value);
    }
  }

  private static boolean isDowngrade(Uri referrer, Uri target) {
    return referrer.isSecured() && !target.isSecured();
  }

  // the origin-only URL a browser sends as Referer, with a trailing slash
  private static Uri originOnly(Uri uri) {
    int port = uri.getPort() == uri.getSchemeDefaultPort() ? -1 : uri.getPort();
    return new Uri(uri.getScheme(), null, uri.getHost(), port, "/", null, null);
  }

  /** https://w3c.github.io/webappsec-referrer-policy/#strip-url */
  static Uri stripForReferrer(Uri uri) {
    return uri.getUserInfo() == null && uri.getFragment() == null
        ? uri
        : new Uri(
            uri.getScheme(),
            null,
            uri.getHost(),
            uri.getPort(),
            uri.getPath(),
            uri.getQuery(),
            null);
  }

  /** https://html.spec.whatwg.org/multipage/browsers.html#ascii-serialisation-of-an-origin */
  static String serializeOrigin(Uri uri) {
    String scheme = uri.isWebSocket() ? (uri.isSecured() ? Uri.HTTPS : Uri.HTTP) : uri.getScheme();
    int port = uri.getPort();
    return port == -1 || port == uri.getSchemeDefaultPort()
        ? scheme + "://" + uri.getHost()
        : scheme + "://" + uri.getHost() + ":" + port;
  }

  /**
   * https://w3c.github.io/webappsec-referrer-policy/#determine-requests-referrer
   *
   * @param referrer the request's referrer, already stripped
   * @param target the request's URL
   * @return the referrer to send, or null if none
   */
  Uri referrer(Uri referrer, Uri target) {
    Uri referrerUrl =
        referrer.toUrl().length() > MAX_REFERRER_LENGTH ? originOnly(referrer) : referrer;
    switch (this) {
      case NO_REFERRER:
        return null;
      case ORIGIN:
        return originOnly(referrer);
      case UNSAFE_URL:
        return referrerUrl;
      case STRICT_ORIGIN:
        return isDowngrade(referrer, target) ? null : originOnly(referrer);
      case SAME_ORIGIN:
        return referrer.isSameBase(target) ? referrerUrl : null;
      case ORIGIN_WHEN_CROSS_ORIGIN:
        return referrer.isSameBase(target) ? referrerUrl : originOnly(referrer);
      case NO_REFERRER_WHEN_DOWNGRADE:
        return isDowngrade(referrer, target) ? null : referrerUrl;
      default: // STRICT_ORIGIN_WHEN_CROSS_ORIGIN
        if (referrer.isSameBase(target)) {
          return referrerUrl;
        }
        return isDowngrade(referrer, target) ? null : originOnly(referrer);
    }
  }

  /**
   * https://fetch.spec.whatwg.org/#append-a-request-origin-header, for a request that isn't a
   * redirect hop, as Chrome applies it to a navigation, such as a form submission: Chrome doesn't
   * apply the referrer policy to the Origin of a fetch() request
   *
   * @param document the document sending the request
   * @param target the request's URL
   * @return the Origin header value
   */
  String origin(Uri document, Uri target) {
    switch (this) {
      case NO_REFERRER:
        return NULL_ORIGIN;
      case NO_REFERRER_WHEN_DOWNGRADE:
      case STRICT_ORIGIN:
      case STRICT_ORIGIN_WHEN_CROSS_ORIGIN:
        return isDowngrade(document, target) ? NULL_ORIGIN : serializeOrigin(document);
      case SAME_ORIGIN:
        return document.isSameBase(target) ? serializeOrigin(document) : NULL_ORIGIN;
      default:
        return serializeOrigin(document);
    }
  }
}
