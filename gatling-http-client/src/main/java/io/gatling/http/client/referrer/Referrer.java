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

/**
 * The referrer, referrer policy and origin of a request sent on behalf of a document, from which
 * the Referer and Origin headers are computed for each hop, like Chrome does for a navigation, such
 * as a form submission (a fetch() request, unlike a navigation, never gets a "null" Origin from the
 * referrer policy):
 *
 * <ul>
 *   <li>the Referer is computed from the previous hop's one with the current policy, so it can only
 *       lose information along a redirect chain
 *   <li>a redirect response's Referrer-Policy header replaces the policy for the next hops
 *   <li>the Origin is computed with the policy for the first hop only, then kept, except that any
 *       cross-origin redirect hop turns it into "null"
 *   <li>a WebSocket handshake never has a Referer, and always has the document's origin as Origin,
 *       whatever the policy
 * </ul>
 */
public final class Referrer {

  private final Uri referrer;
  private final ReferrerPolicy policy;
  private final String origin;

  private Referrer(Uri referrer, ReferrerPolicy policy, String origin) {
    this.referrer = referrer;
    this.policy = policy;
    this.origin = origin;
  }

  /**
   * @param document the URL of the document sending the requests
   * @param policy the document's referrer policy
   * @return the referrer of a request the document sends
   */
  public static Referrer forDocument(Uri document, ReferrerPolicy policy) {
    // origin is computed when the request is resolved, as it depends on its target
    return new Referrer(ReferrerPolicy.stripForReferrer(document), policy, null);
  }

  /**
   * @param target the URL the request is sent to
   * @return the referrer as sent to target: getReferrer is the Referer header and getOrigin the
   *     Origin header
   */
  public Referrer resolve(Uri target) {
    if (target.isWebSocket()) {
      // https://fetch.spec.whatwg.org/#append-a-request-origin-header: websocket mode
      String documentOrigin =
          origin != null
              ? origin
              : referrer != null ? ReferrerPolicy.serializeOrigin(referrer) : null;
      return new Referrer(null, policy, documentOrigin);
    }
    Uri sentReferrer = referrer == null ? null : policy.referrer(referrer, target);
    // for the first hop, referrer is still the document's URL
    String sentOrigin = origin != null ? origin : policy.origin(referrer, target);
    return new Referrer(sentReferrer, policy, sentOrigin);
  }

  /**
   * @param from the URL of the redirected request
   * @param to the URL the request is redirected to
   * @param redirectPolicy the policy defined by the redirect response, null if none
   * @return the referrer of the request sent to the redirect location, to be resolved against it
   */
  public Referrer redirect(Uri from, Uri to, ReferrerPolicy redirectPolicy) {
    String redirectOrigin =
        origin == null || from.isSameBase(to) ? origin : ReferrerPolicy.NULL_ORIGIN;
    return new Referrer(referrer, redirectPolicy != null ? redirectPolicy : policy, redirectOrigin);
  }

  /**
   * @return the request's referrer, null if none: the Referer header value once resolved
   */
  public Uri getReferrer() {
    return referrer;
  }

  public ReferrerPolicy getPolicy() {
    return policy;
  }

  /**
   * @return the Origin header value once resolved, null before
   */
  public String getOrigin() {
    return origin;
  }

  @Override
  public String toString() {
    return "Referrer{referrer=" + referrer + ", policy=" + policy + ", origin=" + origin + '}';
  }
}
