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

import static io.gatling.http.client.referrer.ReferrerPolicy.*;
import static org.junit.jupiter.api.Assertions.*;

import io.gatling.http.client.uri.Uri;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

// expectations observed with Chrome 158, with form submissions
class ReferrerPolicyTest {

  private static final Uri PAGE = Uri.create("https://a.test:8443/page?id=0");
  private static final String FULL = "https://a.test:8443/page?id=0";
  private static final String ORIGIN_ONLY = "https://a.test:8443/";
  private static final String SERIALIZED_ORIGIN = "https://a.test:8443";

  private static final Uri SAME = Uri.create("https://a.test:8443/x");
  private static final Uri CROSS = Uri.create("https://b.test:8443/x");
  private static final Uri DOWNGRADE = Uri.create("http://b.test:8080/x");
  private static final Uri LOCALHOST = Uri.create("http://localhost:8080/x");

  private static String referer(ReferrerPolicy policy, Uri target) {
    Uri referrer = policy.referrer(PAGE, target);
    return referrer == null ? null : referrer.toUrl();
  }

  private static void assertReferers(
      ReferrerPolicy policy, String same, String cross, String downgrade, String localhost) {
    assertEquals(same, referer(policy, SAME), policy + " same-origin");
    assertEquals(cross, referer(policy, CROSS), policy + " cross-origin");
    assertEquals(downgrade, referer(policy, DOWNGRADE), policy + " downgrade");
    assertEquals(localhost, referer(policy, LOCALHOST), policy + " localhost");
  }

  @Test
  void parseKeepsTheLastValidToken() {
    assertEquals(ORIGIN, parse(List.of("foo, origin")));
    assertEquals(ORIGIN, parse(List.of("origin, foo")));
    assertEquals(NO_REFERRER, parse(List.of("unsafe-url, no-referrer")));
    assertEquals(SAME_ORIGIN, parse(List.of("origin", "same-origin")));
  }

  @Test
  void parseIgnoresCaseAndWhitespaces() {
    assertEquals(ORIGIN, parse(List.of("ORIGIN")));
    assertEquals(ORIGIN, parse(List.of(" origin ")));
    assertEquals(
        STRICT_ORIGIN_WHEN_CROSS_ORIGIN, parse(List.of("Strict-Origin-When-Cross-Origin")));
  }

  @Test
  void parseReturnsNullWithoutValidToken() {
    assertNull(parse(List.of("foo")));
    assertNull(parse(List.of("")));
    assertNull(parse(Collections.emptyList()));
  }

  @Test
  void fromAttributeIgnoresCaseButNotLegacyKeywords() {
    assertEquals(NO_REFERRER, fromAttribute("No-Referrer"));
    assertNull(fromAttribute("never"));
    assertNull(fromAttribute("foo"));
    assertNull(fromAttribute(""));
  }

  @Test
  void fromMetaContentSupportsLegacyKeywords() {
    assertEquals(NO_REFERRER, fromMetaContent("No-Referrer"));
    assertEquals(NO_REFERRER, fromMetaContent("never"));
    assertEquals(UNSAFE_URL, fromMetaContent("always"));
    assertEquals(STRICT_ORIGIN_WHEN_CROSS_ORIGIN, fromMetaContent("default"));
    assertEquals(ORIGIN_WHEN_CROSS_ORIGIN, fromMetaContent("origin-when-crossorigin"));
  }

  @Test
  void fromMetaContentIgnoresInvalidValuesAndLists() {
    assertNull(fromMetaContent("foo"));
    assertNull(fromMetaContent("no-referrer, unsafe-url"));
    assertNull(fromMetaContent(""));
  }

  @Test
  void defaultIsStrictOriginWhenCrossOrigin() {
    assertEquals(STRICT_ORIGIN_WHEN_CROSS_ORIGIN, DEFAULT);
  }

  @Test
  void referer() {
    assertReferers(STRICT_ORIGIN_WHEN_CROSS_ORIGIN, FULL, ORIGIN_ONLY, null, null);
    assertReferers(NO_REFERRER, null, null, null, null);
    assertReferers(SAME_ORIGIN, FULL, null, null, null);
    assertReferers(ORIGIN, ORIGIN_ONLY, ORIGIN_ONLY, ORIGIN_ONLY, ORIGIN_ONLY);
    assertReferers(STRICT_ORIGIN, ORIGIN_ONLY, ORIGIN_ONLY, null, null);
    assertReferers(ORIGIN_WHEN_CROSS_ORIGIN, FULL, ORIGIN_ONLY, ORIGIN_ONLY, ORIGIN_ONLY);
    assertReferers(NO_REFERRER_WHEN_DOWNGRADE, FULL, FULL, null, null);
    assertReferers(UNSAFE_URL, FULL, FULL, FULL, FULL);
  }

  @Test
  void refererFromAnInsecurePageIsNeverADowngrade() {
    Uri page = Uri.create("http://a.test/page");
    assertEquals("http://a.test/", STRICT_ORIGIN.referrer(page, CROSS).toUrl());
    assertEquals("http://a.test/page", NO_REFERRER_WHEN_DOWNGRADE.referrer(page, CROSS).toUrl());
  }

  @Test
  void originOnlyRefererOmitsTheDefaultPort() {
    Uri page = Uri.create("https://a.test:443/page");
    assertEquals("https://a.test/", ORIGIN.referrer(page, CROSS).toUrl());
  }

  @Test
  void referrerIsStrippedOfCredentialsAndFragment() {
    Uri stripped = stripForReferrer(Uri.create("https://user:pwd@a.test/page?q=1#frag"));
    assertEquals("https://a.test/page?q=1", UNSAFE_URL.referrer(stripped, CROSS).toUrl());
  }

  @Test
  void tooLongReferrerIsReducedToItsOrigin() {
    Uri page = Uri.create("https://a.test/page?q=" + "x".repeat(4096));
    assertEquals("https://a.test/", UNSAFE_URL.referrer(page, CROSS).toUrl());
    assertEquals("https://a.test/", STRICT_ORIGIN_WHEN_CROSS_ORIGIN.referrer(page, SAME).toUrl());
  }

  @Test
  void origin() {
    assertEquals(SERIALIZED_ORIGIN, DEFAULT.origin(PAGE, SAME));
    assertEquals(SERIALIZED_ORIGIN, DEFAULT.origin(PAGE, CROSS));
    // the Origin of a downgrade is null, even towards localhost
    assertEquals(NULL_ORIGIN, DEFAULT.origin(PAGE, LOCALHOST));
    assertEquals(NULL_ORIGIN, STRICT_ORIGIN.origin(PAGE, DOWNGRADE));
    assertEquals(NULL_ORIGIN, NO_REFERRER_WHEN_DOWNGRADE.origin(PAGE, DOWNGRADE));

    assertEquals(NULL_ORIGIN, NO_REFERRER.origin(PAGE, SAME));

    assertEquals(SERIALIZED_ORIGIN, SAME_ORIGIN.origin(PAGE, SAME));
    assertEquals(NULL_ORIGIN, SAME_ORIGIN.origin(PAGE, CROSS));

    assertEquals(SERIALIZED_ORIGIN, ORIGIN.origin(PAGE, LOCALHOST));
    assertEquals(SERIALIZED_ORIGIN, ORIGIN_WHEN_CROSS_ORIGIN.origin(PAGE, LOCALHOST));
    assertEquals(SERIALIZED_ORIGIN, UNSAFE_URL.origin(PAGE, LOCALHOST));
  }
}
