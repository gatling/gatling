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

package io.gatling.http.referer

import io.gatling.http.client.referrer.ReferrerPolicy

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

// expectations observed with Chrome 158
class MetaReferrerPolicySpec extends AnyFlatSpecLike with Matchers {
  private def find(html: String): Option[ReferrerPolicy] = MetaReferrerPolicy.find(html.toCharArray)

  "MetaReferrerPolicy" should "find the policy of a meta named referrer" in {
    find("""<head><meta name="referrer" content="no-referrer"></head>""") shouldBe Some(ReferrerPolicy.NO_REFERRER)
    find("<head><meta content=origin name=referrer></head>") shouldBe Some(ReferrerPolicy.ORIGIN)
  }

  it should "ignore case" in {
    find("<HEAD><META NAME='Referrer' CONTENT='No-Referrer'></HEAD>") shouldBe Some(ReferrerPolicy.NO_REFERRER)
  }

  it should "support legacy keywords" in {
    find("""<meta name="referrer" content="never">""") shouldBe Some(ReferrerPolicy.NO_REFERRER)
    find("""<meta name="referrer" content="always">""") shouldBe Some(ReferrerPolicy.UNSAFE_URL)
  }

  it should "keep the last valid one" in {
    find("""<meta name="referrer" content="no-referrer"><meta name="referrer" content="unsafe-url">""") shouldBe Some(ReferrerPolicy.UNSAFE_URL)
    find("""<meta name="referrer" content="no-referrer"><meta name="referrer" content="foo">""") shouldBe Some(ReferrerPolicy.NO_REFERRER)
  }

  it should "ignore invalid values and lists" in {
    find("""<meta name="referrer" content="foo">""") shouldBe None
    find("""<meta name="referrer" content="no-referrer, unsafe-url">""") shouldBe None
  }

  it should "ignore other metas" in {
    find("""<meta name="description" content="no-referrer"><meta http-equiv="referrer" content="no-referrer"><meta charset="utf-8">""") shouldBe None
  }
}
