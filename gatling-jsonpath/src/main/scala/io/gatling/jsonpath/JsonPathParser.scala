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

import scala.annotation.tailrec
import scala.util.parsing.combinator.RegexParsers

import io.gatling.jsonpath.AST._
import io.gatling.shared.util.StringBuilderPool

/**
 * Originally contributed by Nicolas Rémond.
 */
private[jsonpath] object JsonPathParser extends RegexParsers {
  private val stringBuilderPool = new StringBuilderPool

  private def hexChar(text: String, start: Int): Option[Char] =
    if (start + 4 <= text.length && (start until start + 4).forall(i => Character.digit(text.charAt(i), 16) != -1)) {
      Some(Integer.parseInt(text.substring(start, start + 4), 16).toChar)
    } else {
      None
    }

  /**
   * Decode the escape sequences of the content of a quoted string, as defined by RFC 9535 §2.3.1.1: `\b`, `\f`, `\n`, `\r`, `\t`, `\/`, `\\`, `\uXXXX`
   * (surrogate pairs being 2 consecutive `\uXXXX`) and the escaped quote.
   *
   * @param text
   *   the content of the quoted string, without the quotes
   * @param quote
   *   the quote character, the only one that can be escaped on top of the others
   * @return
   *   the decoded content, or an error message if an escape sequence is invalid or if it contains a control character (U+0000 to U+001F), which must be escaped
   */
  private[jsonpath] def unescape(text: String, quote: Char): Either[String, String] =
    text.find(_ < ' ') match {
      case Some(c) => Left(f"Control character U+${c.toInt}%04X must be escaped in strings, eg \\n or \\u000A for a line feed")
      case _       => unescapeSequences(text, quote)
    }

  private def unescapeSequences(text: String, quote: Char): Either[String, String] =
    if (text.indexOf('\\') == -1) {
      Right(text)
    } else {
      val sb = stringBuilderPool.get()

      @tailrec
      def loop(i: Int): Either[String, String] =
        if (i == text.length) {
          Right(sb.toString)
        } else if (text.charAt(i) != '\\') {
          sb.append(text.charAt(i))
          loop(i + 1)
        } else if (i + 1 == text.length) {
          Left("Invalid escape sequence at the end of a string")
        } else {
          text.charAt(i + 1) match {
            case 'b'             => sb.append('\b'); loop(i + 2)
            case 'f'             => sb.append('\f'); loop(i + 2)
            case 'n'             => sb.append('\n'); loop(i + 2)
            case 'r'             => sb.append('\r'); loop(i + 2)
            case 't'             => sb.append('\t'); loop(i + 2)
            case '/'             => sb.append('/'); loop(i + 2)
            case '\\'            => sb.append('\\'); loop(i + 2)
            case c if c == quote => sb.append(quote); loop(i + 2)
            case 'u'             =>
              hexChar(text, i + 2) match {
                case Some(high) if Character.isHighSurrogate(high) =>
                  val low = if (text.startsWith("\\u", i + 6)) hexChar(text, i + 8) else None
                  low match {
                    case Some(l) if Character.isLowSurrogate(l) =>
                      sb.append(high).append(l)
                      loop(i + 12)
                    case _ => Left(s"Invalid escape sequence ${text.substring(i, i + 6)}: a high surrogate must be followed by a low surrogate")
                  }
                case Some(low) if Character.isLowSurrogate(low) =>
                  Left(s"Invalid escape sequence ${text.substring(i, i + 6)}: a low surrogate must follow a high surrogate")
                case Some(c) =>
                  sb.append(c)
                  loop(i + 6)
                case _ => Left(s"Invalid escape sequence ${text.substring(i, math.min(i + 6, text.length))}: \\u must be followed by 4 hexadecimal digits")
              }
            case c => Left(s"Invalid escape sequence \\$c")
          }
        }

      loop(0)
    }

  private val NumberRegex = """-?\d+""".r
  // RFC 9535 §2.3.3.1: no leading zeros, and no -0
  private val StrictIntegerRegex = """0|-?[1-9]\d*""".r
  // quotes are only allowed in the bracket notation, the name must stop at the logical operators and at the union separator,
  // and control characters (U+0000 to U+001F) aren't allowed, as in quoted strings
  private val FieldRegex = """[^*.\[\]()=!<>\s'"&|,\x00-\x1F]+""".r
  // quotes included, so that the whitespace at the beginning of the content isn't skipped
  private val SingleQuotedValueRegex = """'(?:[^'\\]|\\.)*'""".r
  private val DoubleQuotedValueRegex = """"(?:[^"\\]|\\.)*"""".r
  private val NumberValueRegex = """-?\d+(\.\d*)?([eE][+-]?\d+)?""".r
  // RFC 9535 §2.3.5.1: no leading zeros, but -0 is allowed, and at least one digit after the dot
  private val StrictNumberValueRegex = """-?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?""".r

  /// general purpose parsers ///////////////////////////////////////////////

  // RFC 9535 §2.1: the integers in indexes and slices must be in the I-JSON range
  private val MaxIndex = (1L << 53) - 1

  // indexes are clamped to the Int range as no array is that large, so it doesn't change what they select
  private def number: Parser[Int] = NumberRegex >> { s =>
    if (!StrictIntegerRegex.matches(s)) {
      err(s"Integer $s is invalid, integers can't have leading zeros or be -0")
    } else {
      s.toLongOption.filter(l => l >= -MaxIndex && l <= MaxIndex) match {
        case Some(l) => success(math.max(math.min(l, Int.MaxValue), -Int.MaxValue).toInt)
        case _       => err(s"Integer $s is out of the [-(2^53)+1, (2^53)-1] range")
      }
    }
  }

  private def field: Parser[String] = FieldRegex

  private def unquote(regex: Parser[String], quote: Char): Parser[String] =
    regex >> { s =>
      unescape(s.substring(1, s.length - 1), quote) match {
        case Right(value) => success(value)
        case Left(error)  => err(error)
      }
    }
  private def singleQuotedValue = unquote(SingleQuotedValueRegex, '\'')
  private def doubleQuotedValue = unquote(DoubleQuotedValueRegex, '"')
  private def quotedValue: Parser[String] = singleQuotedValue | doubleQuotedValue

  /// array parsers /////////////////////////////////////////////////////////

  private def arraySliceStep: Parser[Option[Int]] = ":" ~> number.?

  private def arraySlice: Parser[ArraySlice] =
    (":" ~> number.?) ~ arraySliceStep.? ^^ { case end ~ step =>
      ArraySlice(None, end, step.flatten.getOrElse(1))
    }

  private def arrayRandomAccess: Parser[Option[ArrayRandomAccess]] =
    rep1("," ~> number).? ^^ (_.map(ArrayRandomAccess))

  private def arraySlicePartial: Parser[ArrayAccessor] =
    number ~ arraySlice ^^ { case i ~ as =>
      as.copy(start = Some(i))
    }

  private def arrayRandomAccessPartial: Parser[ArrayAccessor] =
    number ~ arrayRandomAccess ^^ {
      case i ~ Some(ArrayRandomAccess(indices)) => ArrayRandomAccess(i :: indices)
      case i ~ _                                => ArrayRandomAccess(i :: Nil)
    }

  private def arrayPartial: Parser[ArrayAccessor] =
    arraySlicePartial | arrayRandomAccessPartial

  private[jsonpath] def arrayAccessors: Parser[ArrayAccessor] =
    "[" ~> (arrayPartial | arraySlice) <~ "]"

  /// filters parsers ///////////////////////////////////////////////////////

  private def numberValue: Parser[FilterDirectValue] = NumberValueRegex >> { s =>
    if (!StrictNumberValueRegex.matches(s)) {
      err(s"Number $s is invalid, numbers can't have leading zeros, and must have digits after the dot")
    } else if (s.exists(c => c == '.' || c == 'e' || c == 'E')) {
      success(FilterDirectValue.double(s.toDouble))
    } else {
      success(s.toLongOption.fold(FilterDirectValue.bigInteger(BigInt(s)))(FilterDirectValue.long))
    }
  }

  private def booleanValue: Parser[FilterDirectValue] =
    "true" ^^^ FilterDirectValue.True |
      "false" ^^^ FilterDirectValue.False

  private def nullValue: Parser[FilterValue] =
    "null" ^^^ FilterDirectValue.Null

  private def stringValue: Parser[FilterDirectValue] = quotedValue ^^ { FilterDirectValue.string }
  private def value: Parser[FilterValue] = booleanValue | numberValue | nullValue | stringValue

  private def comparisonOperator: Parser[ComparisonOperator] =
    "==" ^^^ EqOperator |
      "!=" ^^^ NotEqOperator |
      "<=" ^^^ LessOrEqOperator |
      "<" ^^^ LessOperator |
      ">=" ^^^ GreaterOrEqOperator |
      ">" ^^^ GreaterOperator

  private def current: Parser[PathToken] = "@" ^^^ CurrentNode

  private def subQuery: Parser[SubQuery] =
    (current | root) ~ pathSequence ^^ { case c ~ ps => SubQuery(c :: ps) }

  // RFC 9535 §2.3.5.1: only singular queries, that select at most one node, can be compared
  /**
   * RFC 9535 §2.3.5.1 only allows comparing singular queries, made of names and single indexes, which select at most one node. Other queries are compared by
   * the first node they select, so wildcards, slices, unions and descendant segments are rejected, as the result would depend on the order of the nodes.
   *
   * WARNING: this goes beyond RFC 9535, which also rejects filters. Gatling allows queries with filters, comparing the first node they select, so that a value
   * can be compared with one found elsewhere in the document, eg `@.id == $.items[?(@.name == 'foo')].id`, which the RFC has no way to express.
   */
  private def isComparable(value: FilterValue): Boolean =
    value match {
      case SubQuery(_ :: tail) =>
        tail.forall {
          case Field(_)                    => true
          case ArrayRandomAccess(_ :: Nil) => true
          case _: FilterToken              => true
          case _                           => false
        }
      case _ => true
    }

  private val NonSingularQueryMessage =
    "Queries with wildcards, slices, unions or descendant segments may select several nodes and can't be compared. " +
      "To test if any of the nodes matches, use a filter in an existence test instead, eg `@.tags[?(@ == 'x')]` instead of `@.tags[*] == 'x'`"

  private def comparableValue(token: AstToken): Either[String, FilterValue] =
    token match {
      case value: FilterValue           => if (isComparable(value)) Right(value) else Left(NonSingularQueryMessage)
      case function: FunctionExpression => Left(s"The result of ${function.name}() can't be compared")
      case other                        => Left(s"$other can't be compared")
    }

  private def comparison(op: ComparisonOperator, lhs: AstToken, rhs: AstToken): Parser[FilterToken] =
    (for {
      l <- comparableValue(lhs)
      r <- comparableValue(rhs)
    } yield ComparisonFilter(op, l, r)).fold(err, success)

  /// function extensions parsers (RFC 9535 §2.4) ///////////////////////////

  // no whitespace is allowed between the name of a function and the opening parenthesis
  private val FunctionNameRegex = """[a-z][a-z0-9_]*(?=\()""".r

  // the parameters that take a value accept the same queries as comparisons, see isComparable
  private def valueArgument(function: String, arg: AstToken): Either[String, FilterValue] =
    arg match {
      case value: FilterValue if isComparable(value) => Right(value)
      case _                                         =>
        Left(s"The arguments of $function() must be literals, queries that select at most one node, or the result of length(), count() or value()")
    }

  private def nodesArgument(function: String, arg: AstToken): Either[String, SubQuery] =
    arg match {
      case query: SubQuery => Right(query)
      case _               => Left(s"The argument of $function() must be a query")
    }

  private def function(name: String, args: List[AstToken]): Parser[FunctionExpression] =
    ((name, args) match {
      case ("length", arg :: Nil)                        => valueArgument(name, arg).map(LengthFunction)
      case ("count", arg :: Nil)                         => nodesArgument(name, arg).map(CountFunction)
      case ("value", arg :: Nil)                         => nodesArgument(name, arg).map(ValueFunction)
      case ("match" | "search", subject :: regex :: Nil) =>
        for {
          s <- valueArgument(name, subject)
          r <- valueArgument(name, regex)
        } yield RegexFunction(name == "match", s, r)
      case ("length" | "count" | "value", _) => Left(s"$name() takes 1 argument")
      case ("match" | "search", _)           => Left(s"$name() takes 2 arguments")
      case _                                 => Left(s"Unknown function $name(), the supported functions are length(), count(), match(), search() and value()")
    }).fold(err, success)

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def functionArgument: Parser[AstToken] = functionExpression | value | subQuery

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def functionExpression: Parser[FunctionExpression] =
    FunctionNameRegex ~ ("(" ~> repsep(functionArgument, ",") <~ ")") >> { case name ~ args => function(name, args) }

  /// logical expressions parsers ///////////////////////////////////////////

  // a test: an existence test or a function returning a logical value, ie match() or search()
  private def test(token: AstToken): Parser[FilterToken] =
    token match {
      case query: SubQuery              => success(HasFilter(query))
      case filter: FilterToken          => success(filter)
      case function: FunctionExpression => err(s"The result of ${function.name}() must be compared")
      case _                            => err("Literals must be compared")
    }

  private def comparable: Parser[AstToken] = functionExpression | subQuery | value

  private def expression: Parser[FilterToken] =
    comparable ~ (comparisonOperator ~ comparable).? >> {
      case lhs ~ Some(op ~ rhs) => comparison(op, lhs, rhs)
      case token ~ None         => test(token)
    }

  // RFC 9535 §2.3.5.1: `!` negates an existence test or a parenthesized expression, `&&` takes precedence over `||`

  private def notExistenceTest: Parser[FilterToken] = "!" ~> (functionExpression | subQuery) >> test ^^ NotFilter

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def parenthesizedExpression: Parser[FilterToken] =
    "!".? ~ ("(" ~> logicalOrExpression <~ ")") ^^ {
      case Some(_) ~ filter => NotFilter(filter)
      case _ ~ filter       => filter
    }

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def basicExpression: Parser[FilterToken] = parenthesizedExpression | notExistenceTest | expression

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def logicalAndExpression: Parser[FilterToken] =
    basicExpression ~ rep("&&" ~> basicExpression) ^^ { case head ~ tail => tail.foldLeft(head)(BooleanFilter(AndOperator, _, _)) }

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private def logicalOrExpression: Parser[FilterToken] =
    logicalAndExpression ~ rep("||" ~> logicalAndExpression) ^^ { case head ~ tail => tail.foldLeft(head)(BooleanFilter(OrOperator, _, _)) }

  private def recursiveSubscriptFilter: Parser[RecursiveFilterToken] =
    (("..*" | doubleDot) ~> subscriptFilter) ^^ RecursiveFilterToken

  // the parentheses around the expression, as in `[?(@.a)]`, are optional, as in `[?@.a]`
  private[jsonpath] def subscriptFilter: Parser[FilterToken] =
    "[" ~> "?" ~> logicalOrExpression <~ "]"

  /// child accessors parsers ///////////////////////////////////////////////

  // RFC 9535 §2.5: whitespace is allowed between segments, eg `$ .a`, but not after `.` and `..`, eg `$. a`
  private def noWhitespaceAfter(token: String): Parser[Unit] =
    Parser { in =>
      if (!in.atEnd && Character.isWhitespace(in.first)) Error(s"Whitespace isn't allowed after `$token`", in) else Success((), in)
    }

  private def dot: Parser[String] = "." <~ noWhitespaceAfter(".")

  private def doubleDot: Parser[String] = ".." <~ noWhitespaceAfter("..")

  private def quotedNames: Parser[List[String]] = "[" ~> rep1sep(quotedValue, ",") <~ "]"

  private[jsonpath] def subscriptField: Parser[FieldAccessor] =
    quotedNames ^^ {
      case f1 :: Nil => Field(f1)
      case fields    => MultiField(fields)
    }

  private[jsonpath] def dotField: Parser[FieldAccessor] =
    dot ~> field ^^ Field

  private def recursiveField: Parser[FieldAccessor] =
    doubleDot ~> field ^^ RecursiveField

  private def recursiveSubscript: Parser[PathToken] =
    doubleDot ~> (
      ("[" ~ "*" ~ "]") ^^^ RecursiveAnyField
        | quotedNames ^^ {
          case name :: Nil => RecursiveField(name)
          case names       => RecursiveMultiField(names)
        }
        | arrayAccessors ^^ RecursiveArrayAccess
    )

  /// unions parsers ///////////////////////////////////////////////////////

  // the selectors that can be mixed in a union, only tried once the more specific parsers for names only, indexes only, a slice or a filter have failed
  private def unionSelector: Parser[PathToken] =
    quotedValue ^^ Field |
      "*" ^^^ AnyField |
      "?" ~> logicalOrExpression |
      arraySlicePartial |
      arraySlice |
      number ^^ (index => ArrayRandomAccess(index :: Nil))

  private def unionSelectors: Parser[List[PathToken]] = "[" ~> rep1sep(unionSelector, ",") <~ "]"

  private def union: Parser[Union] = unionSelectors ^^ Union

  private def recursiveUnion: Parser[RecursiveUnion] =
    doubleDot ~> unionSelectors >> { selectors =>
      if (selectors.exists(_.isInstanceOf[FilterToken])) {
        err("Filters can't be mixed with other selectors after `..`")
      } else {
        success(RecursiveUnion(selectors))
      }
    }

  private def anyChild: Parser[FieldAccessor] = (".*" | "[" ~ "*" ~ "]") ^^^ AnyField

  private def recursiveAny: Parser[FieldAccessor] = "..*" ^^^ RecursiveAnyField

  private[jsonpath] def fieldAccessors = (
    dotField
      | recursiveSubscriptFilter
      | recursiveAny
      | recursiveField
      | recursiveSubscript
      | anyChild
      | subscriptField
  )

  /// Main parsers //////////////////////////////////////////////////////////

  private def childAccess = fieldAccessors | arrayAccessors

  private[jsonpath] def pathSequence: Parser[List[PathToken]] = rep(childAccess | subscriptFilter | recursiveUnion | union)

  private[jsonpath] def root: Parser[PathToken] = "$" ^^^ RootNode

  private val query: Parser[List[PathToken]] =
    phrase(root ~ pathSequence) ^^ { case r ~ ps => r :: ps }
}

private[jsonpath] final class JsonPathParser {
  private val query = JsonPathParser.query

  private[jsonpath] def parse(jsonpath: String): JsonPathParser.ParseResult[List[PathToken]] = JsonPathParser.parse(query, jsonpath)

  // RFC 9535 §2.1.1: no whitespace is allowed at the beginning or at the end of the expression
  def compile(jsonpath: String): Either[JPError, JsonPath] =
    if (jsonpath.nonEmpty && (Character.isWhitespace(jsonpath.head) || Character.isWhitespace(jsonpath.last))) {
      Left(JPError("Whitespace isn't allowed at the beginning or at the end of JsonPath expressions"))
    } else {
      parse(jsonpath) match {
        case JsonPathParser.Success(q, _) => Right(new JsonPath(q))
        case ns: JsonPathParser.NoSuccess => Left(JPError(ns.msg))
      }
    }
}
