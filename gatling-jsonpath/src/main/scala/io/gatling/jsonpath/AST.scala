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

import java.util.regex.Pattern

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.{ BigIntegerNode, BooleanNode, DoubleNode, LongNode, NullNode, TextNode }

/**
 * Originally contributed by Nicolas Rémond.
 */
object AST {
  sealed trait AstToken extends Product with Serializable
  sealed trait PathToken extends AstToken

  sealed trait FieldAccessor extends PathToken
  case object RootNode extends FieldAccessor
  final case class Field(name: String) extends FieldAccessor
  final case class RecursiveField(name: String) extends FieldAccessor
  final case class MultiField(names: List[String]) extends FieldAccessor
  final case class RecursiveMultiField(names: List[String]) extends FieldAccessor
  case object AnyField extends FieldAccessor
  case object RecursiveAnyField extends FieldAccessor

  sealed trait ArrayAccessor extends PathToken

  /**
   * Slicing of an array, indices start at zero
   *
   * @param start
   *   is the first item that you want (of course)
   * @param stop
   *   is the first item that you do not want
   * @param step,
   *   being positive or negative, defines whether you are moving
   */
  final case class ArraySlice(start: Option[Int], stop: Option[Int], step: Int) extends ArrayAccessor
  object ArraySlice {
    val All: ArraySlice = ArraySlice(None, None, 1)
  }
  final case class ArrayRandomAccess(indices: List[Int]) extends ArrayAccessor

  final case class RecursiveArrayAccess(accessor: ArrayAccessor) extends PathToken

  /**
   * Several selectors mixed in the same brackets, eg `['a',1]` or `[?(@.a),1:]`: the nodes selected by each selector, in the order of the selectors, as in RFC
   * 9535 §2.5.1.2. Unions of names only or of indexes only are parsed as [[MultiField]] and [[ArrayRandomAccess]].
   *
   * @param selectors
   *   [[Field]], [[AnyField]], [[ArrayRandomAccess]] with a single index, [[ArraySlice]] or [[FilterToken]]
   */
  final case class Union(selectors: List[PathToken]) extends PathToken

  /**
   * Several selectors mixed in the same brackets after `..`, eg `..['a',1]`.
   *
   * @param selectors
   *   [[Field]], [[AnyField]], [[ArrayRandomAccess]] with a single index or [[ArraySlice]], filters aren't supported
   */
  final case class RecursiveUnion(selectors: List[PathToken]) extends PathToken

  // JsonPath Filter AST //////////////////////////////////////////////

  case object CurrentNode extends PathToken
  sealed trait FilterValue extends AstToken

  object FilterDirectValue {
    def long(value: Long): FilterDirectValue = FilterDirectValue(new LongNode(value))
    def bigInteger(value: BigInt): FilterDirectValue = FilterDirectValue(new BigIntegerNode(value.bigInteger))
    def double(value: Double): FilterDirectValue = FilterDirectValue(new DoubleNode(value))
    val True: FilterDirectValue = FilterDirectValue(BooleanNode.TRUE)
    val False: FilterDirectValue = FilterDirectValue(BooleanNode.FALSE)
    def string(value: String): FilterDirectValue = FilterDirectValue(new TextNode(value))
    val Null: FilterDirectValue = FilterDirectValue(NullNode.instance)
  }

  final case class FilterDirectValue(node: JsonNode) extends FilterValue

  final case class SubQuery(path: List[PathToken]) extends FilterValue

  sealed trait FilterToken extends PathToken
  final case class HasFilter(query: SubQuery) extends FilterToken
  final case class ComparisonFilter(operator: ComparisonOperator, lhs: FilterValue, rhs: FilterValue) extends FilterToken
  final case class BooleanFilter(operator: BinaryBooleanOperator, lhs: FilterToken, rhs: FilterToken) extends FilterToken
  final case class NotFilter(filter: FilterToken) extends FilterToken

  final case class RecursiveFilterToken(filter: FilterToken) extends PathToken

  // Function extensions (RFC 9535 §2.4) //////////////////////////////

  sealed trait FunctionExpression extends AstToken {
    def name: String
  }

  /** The length of a string, in Unicode characters, or the size of an array or an object, nothing otherwise. */
  final case class LengthFunction(arg: FilterValue) extends FilterValue with FunctionExpression {
    override def name: String = "length"
  }

  /** The number of nodes a query selects. */
  final case class CountFunction(arg: SubQuery) extends FilterValue with FunctionExpression {
    override def name: String = "count"
  }

  /** The node a query selects, nothing if it selects none or several. */
  final case class ValueFunction(arg: SubQuery) extends FilterValue with FunctionExpression {
    override def name: String = "value"
  }

  /**
   * `match()` when fullMatch is true, if the whole subject string matches the I-Regexp, `search()` otherwise, if a part of it does. False if the subject or the
   * regex isn't a string, or if the regex isn't a valid I-Regexp.
   */
  final case class RegexFunction(fullMatch: Boolean, subject: FilterValue, regex: FilterValue) extends FilterToken with FunctionExpression {
    override def name: String = if (fullMatch) "match" else "search"

    // a regex given as a literal is only compiled once
    private[jsonpath] lazy val literalPattern: Option[Pattern] =
      regex match {
        case FilterDirectValue(node) if node.isTextual => IRegexp.compile(node.textValue)
        case _                                         => None
      }
  }
}
