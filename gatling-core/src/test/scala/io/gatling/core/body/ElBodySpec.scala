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

package io.gatling.core.body

import java.nio.charset.StandardCharsets.UTF_8

import io.gatling.ValidationValues
import io.gatling.core.EmptySession
import io.gatling.core.session._
import io.gatling.core.session.el.ElMessages

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class ElBodySpec extends AnyFlatSpecLike with Matchers with ValidationValues with EmptySession {
  private def elBody(string: String): ElBody = ElBody(ElBody.toParts(string, UTF_8).expressionSuccess)

  private val session = emptySession.setAll("id" -> 42, "name" -> "héllo")

  "ElBody" should "resolve as a String, converting the attributes that are not Strings" in {
    elBody("""{"id":#{id},"name":"#{name}"}""")(session).succeeded shouldBe """{"id":42,"name":"héllo"}"""
  }

  it should "resolve a static body" in {
    elBody("static")(session).succeeded shouldBe "static"
    elBody("static").asStringWithCachedBytes(session).succeeded.map(_.string) shouldBe Seq("static")
  }

  it should "resolve an empty body" in {
    elBody("")(session).succeeded shouldBe ""
    elBody("").asStringWithCachedBytes(session).succeeded shouldBe empty
  }

  it should "resolve as chunks, one per part and in the order of the parts" in {
    val chunks = elBody("""{"id":#{id},"name":"#{name}"}""").asStringWithCachedBytes(session).succeeded
    chunks.map(_.string) shouldBe Seq("""{"id":""", "42", ""","name":"""", "héllo", """"}""")
    chunks.map(chunk => new String(chunk.bytes, UTF_8)) shouldBe chunks.map(_.string)
  }

  it should "resolve as a stream" in {
    val is = elBody("""{"id":#{id},"name":"#{name}"}""").asStream(session).succeeded
    new String(is.readAllBytes(), UTF_8) shouldBe """{"id":42,"name":"héllo"}"""
  }

  it should "fail with the failure of the first part that can't be resolved" in {
    val body = elBody("#{id}-#{missing1}-#{missing2}")
    body(session).failed shouldBe ElMessages.undefinedSessionAttribute("missing1").message
    body.asStringWithCachedBytes(session).failed shouldBe ElMessages.undefinedSessionAttribute("missing1").message
  }
}
