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

import scala.jdk.CollectionConverters._

import com.fasterxml.jackson.databind.{ JsonNode, ObjectMapper }
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

/**
 * Runs the JSONPath Compliance Test Suite (https://github.com/jsonpath-standard/jsonpath-compliance-test-suite), the test suite of RFC 9535, as a
 * regression test.
 *
 * Gatling's JsonPath doesn't pass every case: each failing case is listed in [[JsonPathComplianceSpec.ExpectedDeviations]] with the reason why. A case
 * fails the build when it deviates from the RFC without being listed, or when it's listed but now behaves differently, eg because a feature was
 * implemented: then, update the list.
 *
 * The suite is copied in src/test/resources/jsonpath-compliance-test-suite, see the README there to upgrade it.
 */
object JsonPathComplianceSpec {
  sealed abstract class Outcome(val description: String) extends Product with Serializable
  object Outcome {
    case object Pass extends Outcome("behaves as RFC 9535 specifies")
    case object AcceptedInvalid extends Outcome("accepts a selector RFC 9535 says is invalid")
    case object RejectedValid extends Outcome("rejects a selector RFC 9535 says is valid")
    case object OrderOnly extends Outcome("selects the expected nodes, but in another order")
    case object WrongResult extends Outcome("selects other nodes than expected")
  }

  sealed abstract class Deviation(val outcome: Outcome) extends Product with Serializable
  object Deviation {
    // deliberate deviations, see the WARNING comments in the code

    /** A filter applied to an object tests the object itself, not its members. */
    case object FilterOnObject extends Deviation(Outcome.WrongResult)

    /** `..` walks depth-first instead of selecting the children of each node before its descendants. */
    case object DescendantOrder extends Deviation(Outcome.OrderOnly)

    // leniencies: selectors the RFC considers invalid but that we can make sense of

    /** Control characters (U+0000 to U+001F) don't have to be escaped in quoted names and strings. */
    case object ControlCharacters extends Deviation(Outcome.AcceptedInvalid)

    /** Indexes, slice bounds and integers can have leading zeros or be `-0`. */
    case object LeadingZeros extends Deviation(Outcome.AcceptedInvalid)

    /** Number literals can be `00` or have no fractional digits after the dot. */
    case object NumberLiterals extends Deviation(Outcome.AcceptedInvalid)

    /** Whitespace is allowed around the selector and after `.` and `..`. */
    case object Whitespace extends Deviation(Outcome.AcceptedInvalid)

    /** Names in the dot notation can start with a digit or contain a hyphen. */
    case object DotNotationNames extends Deviation(Outcome.AcceptedInvalid)

    // not supported yet

    /** Unions mixing names, indexes, slices, wildcards and filters. */
    case object MixedUnions extends Deviation(Outcome.RejectedValid)

    /** Function extensions: length, count, match, search and value. */
    case object Functions extends Deviation(Outcome.RejectedValid)
  }

  // format: off
  private val ExpectedDeviationsByReason: Seq[(Deviation, Seq[String])] = Seq(
    Deviation.FilterOnObject -> Seq(
      "filter, absolute existence, without segments",
      "filter, existence, without segments",
      "filter, name segment on primitive, selects nothing",
      "filter, object data",
    ),
    Deviation.DescendantOrder -> Seq(
      "basic, descendant segment, wildcard selector, nested arrays",
      "basic, descendant segment, wildcard selector, nested objects",
    ),
    Deviation.ControlCharacters -> Seq(
      "name selector, double quotes, embedded U+0000",
      "name selector, double quotes, embedded U+0001",
      "name selector, double quotes, embedded U+0002",
      "name selector, double quotes, embedded U+0003",
      "name selector, double quotes, embedded U+0004",
      "name selector, double quotes, embedded U+0005",
      "name selector, double quotes, embedded U+0006",
      "name selector, double quotes, embedded U+0007",
      "name selector, double quotes, embedded U+0008",
      "name selector, double quotes, embedded U+0009",
      "name selector, double quotes, embedded U+000A",
      "name selector, double quotes, embedded U+000B",
      "name selector, double quotes, embedded U+000C",
      "name selector, double quotes, embedded U+000D",
      "name selector, double quotes, embedded U+000E",
      "name selector, double quotes, embedded U+000F",
      "name selector, double quotes, embedded U+0010",
      "name selector, double quotes, embedded U+0011",
      "name selector, double quotes, embedded U+0012",
      "name selector, double quotes, embedded U+0013",
      "name selector, double quotes, embedded U+0014",
      "name selector, double quotes, embedded U+0015",
      "name selector, double quotes, embedded U+0016",
      "name selector, double quotes, embedded U+0017",
      "name selector, double quotes, embedded U+0018",
      "name selector, double quotes, embedded U+0019",
      "name selector, double quotes, embedded U+001A",
      "name selector, double quotes, embedded U+001B",
      "name selector, double quotes, embedded U+001C",
      "name selector, double quotes, embedded U+001D",
      "name selector, double quotes, embedded U+001E",
      "name selector, double quotes, embedded U+001F",
      "name selector, single quotes, embedded U+0000",
      "name selector, single quotes, embedded U+0001",
      "name selector, single quotes, embedded U+0002",
      "name selector, single quotes, embedded U+0003",
      "name selector, single quotes, embedded U+0004",
      "name selector, single quotes, embedded U+0005",
      "name selector, single quotes, embedded U+0006",
      "name selector, single quotes, embedded U+0007",
      "name selector, single quotes, embedded U+0008",
      "name selector, single quotes, embedded U+0009",
      "name selector, single quotes, embedded U+000A",
      "name selector, single quotes, embedded U+000B",
      "name selector, single quotes, embedded U+000C",
      "name selector, single quotes, embedded U+000D",
      "name selector, single quotes, embedded U+000E",
      "name selector, single quotes, embedded U+000F",
      "name selector, single quotes, embedded U+0010",
      "name selector, single quotes, embedded U+0011",
      "name selector, single quotes, embedded U+0012",
      "name selector, single quotes, embedded U+0013",
      "name selector, single quotes, embedded U+0014",
      "name selector, single quotes, embedded U+0015",
      "name selector, single quotes, embedded U+0016",
      "name selector, single quotes, embedded U+0017",
      "name selector, single quotes, embedded U+0018",
      "name selector, single quotes, embedded U+0019",
      "name selector, single quotes, embedded U+001A",
      "name selector, single quotes, embedded U+001B",
      "name selector, single quotes, embedded U+001C",
      "name selector, single quotes, embedded U+001D",
      "name selector, single quotes, embedded U+001E",
      "name selector, single quotes, embedded U+001F",
    ),
    Deviation.LeadingZeros -> Seq(
      "filter, equals number, invalid leading 0",
      "index selector, -0",
      "index selector, leading -0",
      "index selector, leading 0",
      "slice selector, end, -0",
      "slice selector, end, leading -0",
      "slice selector, end, leading 0",
      "slice selector, start, -0",
      "slice selector, start, leading -0",
      "slice selector, start, leading 0",
      "slice selector, step, -0",
      "slice selector, step, leading -0",
      "slice selector, step, leading 0",
    ),
    Deviation.NumberLiterals -> Seq(
      "filter, equals number, invalid 00",
      "filter, equals number, invalid no fractional digit",
      "filter, equals number, invalid no fractional digit e",
    ),
    Deviation.Whitespace -> Seq(
      "basic, no leading whitespace",
      "basic, no trailing whitespace",
      "whitespace, selectors, newline between dot and name",
      "whitespace, selectors, newline between recursive descent and name",
      "whitespace, selectors, return between dot and name",
      "whitespace, selectors, return between recursive descent and name",
      "whitespace, selectors, space between dot and name",
      "whitespace, selectors, space between recursive descent and name",
      "whitespace, selectors, tab between dot and name",
      "whitespace, selectors, tab between recursive descent and name",
    ),
    Deviation.DotNotationNames -> Seq(
      "basic, name shorthand, hyphen",
      "basic, name shorthand, number",
    ),
    Deviation.MixedUnions -> Seq(
      "basic, multiple selectors, index and slice",
      "basic, multiple selectors, index and slice, overlapping",
      "basic, multiple selectors, multiple wildcards",
      "basic, multiple selectors, name and index, array data",
      "basic, multiple selectors, name and index, object data",
      "basic, multiple selectors, wildcard and index",
      "basic, multiple selectors, wildcard and name",
      "basic, multiple selectors, wildcard and slice",
      "filter, multiple selectors",
      "filter, multiple selectors, comparison",
      "filter, multiple selectors, comparison filter, index and slice",
      "filter, multiple selectors, filter and index",
      "filter, multiple selectors, filter and slice",
      "filter, multiple selectors, filter and wildcard",
      "filter, multiple selectors, overlapping",
      "filter, non-singular existence, multiple",
    ),
    Deviation.Functions -> Seq(
      "filter, equals, empty node list and special nothing",
      "filter, equals, special nothing",
      "functions, count, count function",
      "functions, count, multiple-selector arg",
      "functions, count, single-node arg",
      "functions, length, arg is a function expression",
      "functions, length, arg is special nothing",
      "functions, length, array data",
      "functions, length, false arg",
      "functions, length, missing data",
      "functions, length, null arg",
      "functions, length, number arg",
      "functions, length, string data",
      "functions, length, string data, unicode",
      "functions, length, true arg",
      "functions, match, alternation",
      "functions, match, alternation, anchored at the end",
      "functions, match, alternation, anchored at the start",
      "functions, match, anchored at the end",
      "functions, match, anchored at the start",
      "functions, match, arg is a function expression",
      "functions, match, don't select match",
      "functions, match, dot in character class",
      "functions, match, dot matcher on \\u2028",
      "functions, match, dot matcher on \\u2029",
      "functions, match, double quotes",
      "functions, match, escaped backslash before dot",
      "functions, match, escaped dot",
      "functions, match, escaped left square bracket",
      "functions, match, escaped right square bracket",
      "functions, match, explicit caret",
      "functions, match, explicit dollar",
      "functions, match, filter, match function, unicode char class negated, uppercase",
      "functions, match, filter, match function, unicode char class, uppercase",
      "functions, match, filter, match function, unicode, surrogate pair",
      "functions, match, found match",
      "functions, match, non-string first arg",
      "functions, match, non-string second arg",
      "functions, match, not a match",
      "functions, match, not matched before a trailing newline",
      "functions, match, regex from the document",
      "functions, match, select non-match",
      "functions, match, single-char escapes in character class",
      "functions, search, alternation",
      "functions, search, arg is a function expression",
      "functions, search, at the end",
      "functions, search, at the start",
      "functions, search, don't select match",
      "functions, search, dot in character class",
      "functions, search, dot matcher on \\u2028",
      "functions, search, dot matcher on \\u2029",
      "functions, search, double quotes",
      "functions, search, escaped backslash before dot",
      "functions, search, escaped dot",
      "functions, search, escaped left square bracket",
      "functions, search, escaped right square bracket",
      "functions, search, filter, search function, unicode char class negated, uppercase",
      "functions, search, filter, search function, unicode char class, uppercase",
      "functions, search, filter, search function, unicode, surrogate pair",
      "functions, search, in the middle",
      "functions, search, non-string first arg",
      "functions, search, non-string second arg",
      "functions, search, not a match",
      "functions, search, regex from the document",
      "functions, search, select non-match",
      "functions, search, single-char escapes in character class",
      "functions, value, multi-value nodelist",
      "functions, value, single-value nodelist",
      "whitespace, functions, newline between arg and comma",
      "whitespace, functions, newline between arg and parenthesis",
      "whitespace, functions, newline between comma and arg",
      "whitespace, functions, newline between parenthesis and arg",
      "whitespace, functions, newlines in a relative singular selector",
      "whitespace, functions, newlines in an absolute singular selector",
      "whitespace, functions, return between arg and comma",
      "whitespace, functions, return between arg and parenthesis",
      "whitespace, functions, return between comma and arg",
      "whitespace, functions, return between parenthesis and arg",
      "whitespace, functions, returns in a relative singular selector",
      "whitespace, functions, returns in an absolute singular selector",
      "whitespace, functions, space between arg and comma",
      "whitespace, functions, space between arg and parenthesis",
      "whitespace, functions, space between comma and arg",
      "whitespace, functions, space between parenthesis and arg",
      "whitespace, functions, spaces in a relative singular selector",
      "whitespace, functions, spaces in an absolute singular selector",
      "whitespace, functions, tab between arg and comma",
      "whitespace, functions, tab between arg and parenthesis",
      "whitespace, functions, tab between comma and arg",
      "whitespace, functions, tab between parenthesis and arg",
      "whitespace, functions, tabs in a relative singular selector",
      "whitespace, functions, tabs in an absolute singular selector",
    ),
  )
  // format: on

  val ExpectedDeviations: Map[String, Deviation] =
    ExpectedDeviationsByReason.flatMap { case (deviation, names) => names.map(_ -> deviation) }.toMap

  final case class TestCase(name: String, json: JsonNode)

  private val Mapper = new ObjectMapper

  val TestCases: Seq[TestCase] = {
    val is = getClass.getResourceAsStream("/jsonpath-compliance-test-suite/cts.json")
    try {
      Mapper.readTree(is).get("tests").elements.asScala.map(json => TestCase(json.get("name").asText, json)).toVector
    } finally {
      is.close()
    }
  }

  private def nodes(array: JsonNode): Seq[JsonNode] = array.elements.asScala.toVector

  private def sorted(nodes: Seq[JsonNode]): Seq[JsonNode] = nodes.sortBy(_.toString)

  def outcome(testCase: TestCase): Outcome = {
    val json = testCase.json
    val invalid = json.path("invalid_selector").asBoolean(false)
    JsonPath.compile(json.get("selector").asText) match {
      case Left(_) => if (invalid) Outcome.Pass else Outcome.RejectedValid
      case Right(_) if invalid => Outcome.AcceptedInvalid
      case Right(path) =>
        val actual = path.query(json.get("document")).toVector
        val alternatives = if (json.has("result")) Seq(nodes(json.get("result"))) else nodes(json.get("results")).map(nodes)
        if (alternatives.contains(actual)) {
          Outcome.Pass
        } else if (alternatives.exists(sorted(_) == sorted(actual))) {
          Outcome.OrderOnly
        } else {
          Outcome.WrongResult
        }
    }
  }
}

class JsonPathComplianceSpec extends AnyFunSuite with Matchers {
  import JsonPathComplianceSpec._

  test("expected deviations must exist in the compliance test suite") {
    ExpectedDeviations.keySet -- TestCases.map(_.name) shouldBe empty
  }

  TestCases.foreach { testCase =>
    test(testCase.name) {
      val expected = ExpectedDeviations.get(testCase.name).fold[Outcome](Outcome.Pass)(_.outcome)
      withClue(s"selector ${testCase.json.get("selector")} ${outcome(testCase).description}, expected it ${expected.description}:") {
        outcome(testCase) shouldBe expected
      }
    }
  }
}
