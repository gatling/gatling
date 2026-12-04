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

package io.gatling.jsonpath

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class IRegexpSpec extends AnyFlatSpec with Matchers {
  private def matches(regex: String, s: String): Boolean = IRegexp.compile(regex).exists(_.matcher(s).matches())

  "IRegexp" should "match any character but line feeds and carriage returns with ." in {
    matches(".", "a") shouldBe true
    matches(".", "\u2028") shouldBe true
    matches(".", "\u0085") shouldBe true
    matches(".", "😀") shouldBe true
    matches(".", "\n") shouldBe false
    matches(".", "\r") shouldBe false
  }

  it should "support character classes, ranges, negations and escapes" in {
    matches("[a-c]+", "abc") shouldBe true
    matches("[^a-c]", "d") shouldBe true
    matches("[^a-c]", "a") shouldBe false
    matches("[.]", ".") shouldBe true
    matches("[.]", "a") shouldBe false
    matches("[-a]", "-") shouldBe true
    matches("[a-]", "-") shouldBe true
    matches("[^-a]", "b") shouldBe true
    matches("[\\]\\[\\-\\\\]+", "][-\\") shouldBe true
    matches("[\\n\\t]", "\t") shouldBe true
    matches("\\.\\*\\{\\|", ".*{|") shouldBe true
  }

  it should "treat the characters that are special in Java regular expressions only as literals" in {
    matches("[a&&b]", "&") shouldBe true
    matches("a#b c", "a#b c") shouldBe true
    matches("<a>", "<a>") shouldBe true
  }

  it should "support Unicode categories" in {
    matches("\\p{Lu}", "Ж") shouldBe true
    matches("\\p{Lu}", "ж") shouldBe false
    matches("\\P{Lu}", "ж") shouldBe true
    matches("[\\p{Nd}a]+", "1a2") shouldBe true
  }

  it should "support quantifiers, groups and alternations" in {
    matches("(ab)+|c?", "abab") shouldBe true
    matches("(ab)+|c?", "") shouldBe true
    matches("a{2}", "aa") shouldBe true
    matches("a{2,}", "aaaa") shouldBe true
    matches("a{1,2}", "aaa") shouldBe false
  }

  it should "treat ^ and $ as anchors" in {
    matches("^ab$", "ab") shouldBe true
    IRegexp.compile("b$").exists(_.matcher("ab\n").find()) shouldBe false
  }

  it should "reject what isn't I-Regexp" in {
    Seq(
      "\\d",
      "\\w",
      "\\s",
      "\\1",
      "(?:a)",
      "a(?=b)",
      "a*?",
      "a++",
      "\\p{IsBasicLatin}",
      "\\p{Foo}",
      "[]",
      "[z-a]",
      "a{2,1}",
      "a{,2}",
      "(a",
      "a)",
      "*a",
      "[a",
      "\\"
    )
      .foreach { regex =>
        withClue(regex) {
          IRegexp.compile(regex) shouldBe None
        }
      }
  }
}
