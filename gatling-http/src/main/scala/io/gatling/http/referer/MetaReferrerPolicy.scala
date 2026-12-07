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

import java.nio.CharBuffer
import java.util.Locale

import io.gatling.http.client.referrer.ReferrerPolicy

/**
 * The policy the `<meta name="referrer">` elements of an HTML page define, https://html.spec.whatwg.org/multipage/semantics.html#meta-referrer. Chrome applies
 * each one when it's inserted, so the resources before it are sent with the previous policy, but Gatling applies the last valid one to the whole page.
 */
private[http] object MetaReferrerPolicy {
  private val MetaTag = """(?i)<meta\s[^>]*>""".r
  private val Attribute = """(?i)(?:^|\s)(name|content)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""".r

  private def attributes(tag: String): Map[String, String] =
    Attribute
      .findAllMatchIn(tag)
      .map { m =>
        val value = Option(m.group(2)).orElse(Option(m.group(3))).getOrElse(m.group(4))
        m.group(1).toLowerCase(Locale.ROOT) -> value
      }
      .toMap

  def find(html: Array[Char]): Option[ReferrerPolicy] =
    MetaTag
      .findAllIn(CharBuffer.wrap(html))
      .flatMap { tag =>
        val attrs = attributes(tag.substring(5, tag.length - 1))
        for {
          name <- attrs.get("name") if name.equalsIgnoreCase("referrer")
          content <- attrs.get("content")
          policy <- Option(ReferrerPolicy.fromMetaContent(content))
        } yield policy
      }
      .foldLeft(Option.empty[ReferrerPolicy])((_, policy) => Some(policy))
}
