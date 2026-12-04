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

import io.gatling.jsonpath.AST._
import io.gatling.jsonpath.JsonPathParser._

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.{ MatchResult, Matcher }
import org.scalatest.matchers.should.Matchers

class JsonPathParserSpec extends AnyFlatSpec with Matchers with ParsingMatchers {
  "Escape sequences" should "be decoded" in {
    unescape("foo", '\'') shouldBe Right("foo")
    unescape("""a\b\f\n\r\t\/\\z""", '\'') shouldBe Right("a\b\f\n\r\t/\\z")
    unescape("""I\'m""", '\'') shouldBe Right("I'm")
    unescape("""say \"hi\"""", '"') shouldBe Right("say \"hi\"")
    unescape("\\u0041\\u00e9", '\'') shouldBe Right("Aé")
    unescape("\\uD83D\\uDE00", '\'') shouldBe Right("\uD83D\uDE00")
  }

  they should "be rejected when invalid" in {
    unescape("""\"""", '\'') shouldBe a[Left[_, _]]
    unescape("""\'""", '"') shouldBe a[Left[_, _]]
    unescape("""\x""", '\'') shouldBe Left("Invalid escape sequence \\x")
    unescape("\\u004", '\'') shouldBe Left("Invalid escape sequence \\u004: \\u must be followed by 4 hexadecimal digits")
    unescape("\\u+041", '\'') shouldBe a[Left[_, _]]
    unescape("\\uD83D", '\'') shouldBe a[Left[_, _]]
    unescape("\\uD83Dx", '\'') shouldBe a[Left[_, _]]
    unescape("\\uDE00", '\'') shouldBe Left("Invalid escape sequence \\uDE00: a low surrogate must follow a high surrogate")
    unescape("""\""", '\'') shouldBe a[Left[_, _]]
  }

  "Control characters" should "be rejected in strings unless escaped" in {
    unescape("a\tb", '\'') shouldBe Left("Control character U+0009 must be escaped in strings, eg \\n or \\u000A for a line feed")
    unescape("a\nb", '\'') shouldBe a[Left[_, _]]
    unescape("\u0000", '\'') shouldBe a[Left[_, _]]
    unescape("\\t", '\'') shouldBe Right("\t")
    unescape("\\u001F", '\'') shouldBe Right("\u001F")
    JsonPath.compile("$['a\nb']") shouldBe Symbol("left")
    JsonPath.compile("$[?@.a == 'a\tb']") shouldBe Symbol("left")
    JsonPath.compile("$['a\\nb']") shouldBe Symbol("right")
  }

  they should "be rejected in names in the dot notation" in {
    JsonPath.compile("$.a\u0001b") shouldBe Symbol("left")
    JsonPath.compile("$.a\u001Fb") shouldBe Symbol("left")
    JsonPath.compile("$[?@.a\u0000b]") shouldBe Symbol("left")
  }

  "Field parsing" should "work with standard names" in {
    def shouldParseField(name: String) = {
      val field = Field(name)
      parse(dotField, s".$name") should beParsedAs(field)
      parse(subscriptField, s"['$name']") should beParsedAs(field)
      parse(subscriptField, s"""["$name"]""") should beParsedAs(field)
    }

    shouldParseField("foo")
    shouldParseField("$foo")
    shouldParseField("Foo$1bar")
    shouldParseField("_1-2-3")
    shouldParseField("ñ1çölå$")
    shouldParseField("#token")
  }

  it should "work with the root object" in {
    parse(JsonPathParser.root, "$") should beParsedAs(RootNode)
  }

  it should "work when having multiple fields" in {
    parse(fieldAccessors, "['foo', 'bar', 'baz']") should beParsedAs(MultiField(List("foo", "bar", "baz")))
    parse(fieldAccessors, "['a', 'b c', 'd.e']") should beParsedAs(MultiField(List("a", "b c", "d.e")))
  }

  it should "support single quoted fields" in {
    parse(fieldAccessors, "['foo']") should beParsedAs(Field("foo"))
    parse(fieldAccessors, "['']") should beParsedAs(Field(""))
    parse(fieldAccessors, """['I\'m happy']""") should beParsedAs(Field("I'm happy"))
  }

  it should "support double quoted fields" in {
    parse(fieldAccessors, """["foo"]""") should beParsedAs(Field("foo"))
    parse(fieldAccessors, """["say \"hello\"!"]""") should beParsedAs(Field("""say "hello"!"""))
    parse(fieldAccessors, """["\"foo\""]""") should beParsedAs(Field("\"foo\""))
  }

  it should "support the 'any fields' syntax" in {
    parse(fieldAccessors, ".*") should beParsedAs(AnyField)
    parse(fieldAccessors, "[*]") should beParsedAs(AnyField)
    // quoted, it's a name
    parse(fieldAccessors, "['*']") should beParsedAs(Field("*"))
    parse(fieldAccessors, """["*"]""") should beParsedAs(Field("*"))
  }

  "Array parsing" should "work with random array accessors" in {
    parse(arrayAccessors, "[1]") should beParsedAs(ArrayRandomAccess(1 :: Nil))
    parse(arrayAccessors, "[42]") should beParsedAs(ArrayRandomAccess(42 :: Nil))
    parse(arrayAccessors, "[-1]") should beParsedAs(ArrayRandomAccess(-1 :: Nil))
    parse(arrayAccessors, "[-1,42 , -9]") should beParsedAs(ArrayRandomAccess(-1 :: 42 :: -9 :: Nil))
  }

  it should "should parse correctly the array slice operator" in {
    // 1 separator
    parse(arrayAccessors, "[:]") should beParsedAs(ArraySlice(None, None, 1))
    parse(arrayAccessors, "[2:]") should beParsedAs(ArraySlice(Some(2), None, 1))
    parse(arrayAccessors, "[:2]") should beParsedAs(ArraySlice(None, Some(2), 1))
    parse(arrayAccessors, "[2:4]") should beParsedAs(ArraySlice(Some(2), Some(4), 1))

    // 2 separators
    parse(arrayAccessors, "[::]") should beParsedAs(ArraySlice(None, None, 1))
    parse(arrayAccessors, "[::2]") should beParsedAs(ArraySlice(None, None, 2))
    parse(arrayAccessors, "[2::]") should beParsedAs(ArraySlice(Some(2), None, 1))
    parse(arrayAccessors, "[4::2]") should beParsedAs(ArraySlice(Some(4), None, 2))
    parse(arrayAccessors, "[:4:2]") should beParsedAs(ArraySlice(None, Some(4), 2))
    parse(arrayAccessors, "[0:8:2]") should beParsedAs(ArraySlice(Some(0), Some(8), 2))
  }

  it should "work with array access on the root object" in {
    new JsonPathParser().parse("$[1]").get should be(RootNode :: ArrayRandomAccess(List(1)) :: Nil)
    new JsonPathParser().parse("$[*]").get should be(RootNode :: AnyField :: Nil)
  }

  it should "work with array access on fields" in {
    parse(pathSequence, ".foo[1]").get should be(Field("foo") :: ArrayRandomAccess(List(1)) :: Nil)
    parse(pathSequence, ".ñ1çölå$[*]").get should be(Field("ñ1çölå$") :: AnyField :: Nil)
  }

  it should "work with array access on subscript fields" in {
    parse(pathSequence, "['foo'][1]").get should be(Field("foo") :: ArrayRandomAccess(List(1)) :: Nil)
    parse(pathSequence, "['ñ1çölå$'][*]").get should be(Field("ñ1çölå$") :: AnyField :: Nil)
  }

  "Dot fields" should "get parsed properly" in {
    parse(dotField, ".foo") should beParsedAs(Field("foo"))
    parse(dotField, ".ñ1çölå$") should beParsedAs(Field("ñ1çölå$"))
  }

  it should "work on the root element" in {
    new JsonPathParser().parse("$.foo").get should be(RootNode :: Field("foo") :: Nil)
    new JsonPathParser().parse("$['foo']").get should be(RootNode :: Field("foo") :: Nil)

    // TODO  : how to access childs w/ ['xxx'] notation
    new JsonPathParser().parse("$..foo").get should be(RootNode :: RecursiveField("foo") :: Nil)
  }

  // cf : http://goessner.net/articles/JsonPath
  "Expressions from Goessner specs" should "be correctly parsed" in {
    def shouldParse(query: String, expected: Any) =
      new JsonPathParser().parse(query).get should be(expected)

    shouldParse(
      "$.store.book[0].title",
      List(
        RootNode,
        Field("store"),
        Field("book"),
        ArrayRandomAccess(List(0)),
        Field("title")
      )
    )
    shouldParse(
      "$['store']['book'][0]['title']",
      List(
        RootNode,
        Field("store"),
        Field("book"),
        ArrayRandomAccess(List(0)),
        Field("title")
      )
    )
    shouldParse(
      "$.store.book[*].author",
      List(
        RootNode,
        Field("store"),
        Field("book"),
        AnyField,
        Field("author")
      )
    )
    shouldParse("$..author", List(RootNode, RecursiveField("author")))
    shouldParse("$.store.*", List(RootNode, Field("store"), AnyField))
    shouldParse("$.store..price", List(RootNode, Field("store"), RecursiveField("price")))
    shouldParse("$..*", List(RootNode, RecursiveAnyField))
    shouldParse("$.*", List(RootNode, AnyField))
    shouldParse("$..book[2]", List(RootNode, RecursiveField("book"), ArrayRandomAccess(List(2))))
    shouldParse("$.book[*]", List(RootNode, Field("book"), AnyField))
    shouldParse("$..book[*]", List(RootNode, RecursiveField("book"), AnyField))
    shouldParse("$..['book']", List(RootNode, RecursiveField("book")))
    shouldParse("$..['book','bicycle']", List(RootNode, RecursiveMultiField(List("book", "bicycle"))))
    shouldParse("$..[*]", List(RootNode, RecursiveAnyField))
    shouldParse("$..[0]", List(RootNode, RecursiveArrayAccess(ArrayRandomAccess(List(0)))))
    shouldParse("$..[0,-1]", List(RootNode, RecursiveArrayAccess(ArrayRandomAccess(List(0, -1)))))
    shouldParse("$..[1:3]", List(RootNode, RecursiveArrayAccess(ArraySlice(Some(1), Some(3), 1))))
    shouldParse(
      "$.store['store']..book['book'][0].title..title['title'].*..*.book[*]..book[*]",
      List(
        RootNode,
        Field("store"),
        Field("store"),
        RecursiveField("book"),
        Field("book"),
        ArrayRandomAccess(List(0)),
        Field("title"),
        RecursiveField("title"),
        Field("title"),
        AnyField,
        RecursiveAnyField,
        Field("book"),
        AnyField,
        RecursiveField("book"),
        AnyField
      )
    )
  }

  "Failures" should "be handled gracefully" in {
    def gracefulFailure(query: String): Unit =
      new JsonPathParser().parse(query) match {
        case JsonPathParser.Failure(msg, _) =>
          info(s"""that's an expected failure for "$query": $msg""")
        case other =>
          fail(s"""a Failure was expected but instead, for "$query" got: $other""")
      }

    gracefulFailure("")
    gracefulFailure("foo")
    gracefulFailure("$f")
    gracefulFailure("$.[42]")
    gracefulFailure("$.[1:2,3]")
    gracefulFailure("$.[?(@.foo && 2)]")
  }

  "Filters" should "work with subqueries" in {
    parse(subscriptFilter, "[?(@..foo)]") should beParsedAs(
      HasFilter(SubQuery(List(CurrentNode, RecursiveField("foo"))))
    )
    parse(subscriptFilter, "[?(@.foo.baz)]") should beParsedAs(
      HasFilter(SubQuery(List(CurrentNode, Field("foo"), Field("baz"))))
    )
    parse(subscriptFilter, "[?(@['foo'])]") should beParsedAs(
      HasFilter(SubQuery(List(CurrentNode, Field("foo"))))
    )

    new JsonPathParser().parse("$.things[?(@.foo.bar)]").get should be(
      RootNode
        :: Field("things")
        :: HasFilter(SubQuery(CurrentNode :: Field("foo") :: Field("bar") :: Nil))
        :: Nil
    )
  }

  it should "work with some predefined comparison operators" in {
    // Check all supported ordering operators
    parse(subscriptFilter, "[?(@ == 2)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@==2)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@ <= 2)]") should beParsedAs(
      ComparisonFilter(LessOrEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@<=2)]") should beParsedAs(
      ComparisonFilter(LessOrEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@ >= 2)]") should beParsedAs(
      ComparisonFilter(GreaterOrEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@>=2)]") should beParsedAs(
      ComparisonFilter(GreaterOrEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@ < 2)]") should beParsedAs(
      ComparisonFilter(LessOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@<2)]") should beParsedAs(
      ComparisonFilter(LessOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@ > 2)]") should beParsedAs(
      ComparisonFilter(GreaterOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@>2)]") should beParsedAs(
      ComparisonFilter(GreaterOperator, SubQuery(List(CurrentNode)), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(@ == true)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.True)
    )
    parse(subscriptFilter, "[?(@==true)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.True)
    )
    parse(subscriptFilter, "[?(@ != false)]") should beParsedAs(
      ComparisonFilter(NotEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.False)
    )
    parse(subscriptFilter, "[?(@!=false)]") should beParsedAs(
      ComparisonFilter(NotEqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.False)
    )
    parse(subscriptFilter, "[?(@ == null)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.Null)
    )
    parse(subscriptFilter, "[?(@==null)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), FilterDirectValue.Null)
    )

    // Trickier Json path expressions
    parse(subscriptFilter, "[?(@.foo == 2)]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode, Field("foo"))), FilterDirectValue.long(2))
    )
    parse(subscriptFilter, "[?(true == @.foo)]") should beParsedAs(
      ComparisonFilter(EqOperator, FilterDirectValue.True, SubQuery(List(CurrentNode, Field("foo"))))
    )
    parse(subscriptFilter, "[?(2 == @['foo'])]") should beParsedAs(
      ComparisonFilter(EqOperator, FilterDirectValue.long(2), SubQuery(List(CurrentNode, Field("foo"))))
    )

    // Allow reference to the root object
    parse(subscriptFilter, "[?(@ == $['foo'])]") should beParsedAs(
      ComparisonFilter(EqOperator, SubQuery(List(CurrentNode)), SubQuery(List(RootNode, Field("foo"))))
    )

    new JsonPathParser().parse("$['points'][?(@['y'] >= 3)].id").get should be(
      RootNode
        :: Field("points")
        :: ComparisonFilter(GreaterOrEqOperator, SubQuery(List(CurrentNode, Field("y"))), FilterDirectValue.long(3))
        :: Field("id") :: Nil
    )

    new JsonPathParser().parse("$.points[?(@['id']=='i4')].x").get should be(
      RootNode
        :: Field("points")
        :: ComparisonFilter(EqOperator, SubQuery(List(CurrentNode, Field("id"))), FilterDirectValue.string("i4"))
        :: Field("x") :: Nil
    )

    new JsonPathParser().parse("""$.points[?(@['id']=="i4")].x""").get should be(
      RootNode
        :: Field("points")
        :: ComparisonFilter(EqOperator, SubQuery(List(CurrentNode, Field("id"))), FilterDirectValue.string("i4"))
        :: Field("x") :: Nil
    )
  }

  it should "work with some predefined boolean operators" in {
    parse(subscriptFilter, "[?(@.foo && @.bar)]") should beParsedAs(
      BooleanFilter(
        AndOperator,
        HasFilter(SubQuery(List(CurrentNode, Field("foo")))),
        HasFilter(SubQuery(List(CurrentNode, Field("bar"))))
      )
    )

    parse(subscriptFilter, "[?(@.foo || @.bar)]") should beParsedAs(
      BooleanFilter(
        OrOperator,
        HasFilter(SubQuery(List(CurrentNode, Field("foo")))),
        HasFilter(SubQuery(List(CurrentNode, Field("bar"))))
      )
    )

    parse(subscriptFilter, "[?(@.foo || @.bar && @.quix)]") should beParsedAs(
      BooleanFilter(
        OrOperator,
        HasFilter(SubQuery(CurrentNode :: Field("foo") :: Nil)),
        BooleanFilter(
          AndOperator,
          HasFilter(SubQuery(CurrentNode :: Field("bar") :: Nil)),
          HasFilter(SubQuery(CurrentNode :: Field("quix") :: Nil))
        )
      )
    )

    parse(subscriptFilter, "[?(@.foo && @.bar || @.quix)]") should beParsedAs(
      BooleanFilter(
        OrOperator,
        BooleanFilter(
          AndOperator,
          HasFilter(SubQuery(CurrentNode :: Field("foo") :: Nil)),
          HasFilter(SubQuery(CurrentNode :: Field("bar") :: Nil))
        ),
        HasFilter(SubQuery(CurrentNode :: Field("quix") :: Nil))
      )
    )

    parse(subscriptFilter, "[?(@.foo || @.bar <= 2)]") should beParsedAs(
      BooleanFilter(
        OrOperator,
        HasFilter(SubQuery(List(CurrentNode, Field("foo")))),
        ComparisonFilter(LessOrEqOperator, SubQuery(List(CurrentNode, Field("bar"))), FilterDirectValue.long(2))
      )
    )
  }
}

trait ParsingMatchers {
  class SuccessBeMatcher[+T <: AstToken](expected: T) extends Matcher[JsonPathParser.ParseResult[AstToken]] {
    def apply(left: JsonPathParser.ParseResult[AstToken]): MatchResult =
      left match {
        case JsonPathParser.Success(res, _) =>
          MatchResult(
            expected == res,
            s"$res is not equal to expected value $expected",
            s"$res is equal to $expected but it shouldn't be"
          )
        case JsonPathParser.NoSuccess(msg, _) =>
          MatchResult(
            matches = false,
            s"parsing issue, $msg",
            s"parsing issue, $msg"
          )
        case error: JsonPathParser.Error =>
          throw new Exception(error.toString)
        case failure: JsonPathParser.Failure =>
          throw new Exception(failure.toString)
      }
  }

  def beParsedAs[T <: AstToken](expected: T): SuccessBeMatcher[T] = new SuccessBeMatcher(expected)
}
