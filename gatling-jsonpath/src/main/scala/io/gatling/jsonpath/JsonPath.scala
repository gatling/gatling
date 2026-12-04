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
import scala.math.abs

import io.gatling.jsonpath.AST._

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.{ IntNode, MissingNode }
import com.fasterxml.jackson.databind.node.JsonNodeType._

final case class JPError(reason: String)

/**
 * Originally contributed by Nicolas Rémond.
 */
object JsonPath {
  private val JsonPathParser = ThreadLocal.withInitial[JsonPathParser](() => new JsonPathParser)

  def compile(query: String): Either[JPError, JsonPath] =
    JsonPathParser.get.compile(query)

  def query(query: String, jsonObject: JsonNode): Either[JPError, Iterator[JsonNode]] =
    compile(query).map(_.query(jsonObject))
}

final class JsonPath(private[gatling] val path: List[PathToken]) {
  def query(jsonNode: JsonNode): Iterator[JsonNode] = new JsonPathWalker(jsonNode, path).walk()
}

final class JsonPathWalker(rootNode: JsonNode, fullPath: List[PathToken]) {
  def walk(): Iterator[JsonNode] = walk(rootNode, fullPath)

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private[this] def walk(node: JsonNode, query: List[PathToken]): Iterator[JsonNode] =
    query match {
      case head :: tail => walk1(node, head, tail)
      case _            => Iterator.single(node)
    }

  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private[this] def walk1(node: JsonNode, queryHead: PathToken, queryTail: List[PathToken]): Iterator[JsonNode] =
    queryHead match {
      case RootNode => walk(rootNode, queryTail)

      case CurrentNode => walk(node, queryTail)

      case Field(name) =>
        val child = node.get(name)
        if (child == null) Iterator.empty else walk(child, queryTail)

      case RecursiveField(name) => new RecursiveFieldIterator(node, name).flatMap(walk(_, queryTail))

      case MultiField(fieldNames) =>
        if (node.getNodeType == OBJECT) {
          fieldNames.iterator
            .flatMap { name =>
              val child = node.get(name)
              if (child == null) Iterator.empty else walk(child, queryTail)
            }
        } else {
          Iterator.empty
        }

      case AnyField =>
        if (node.isContainerNode) {
          node.elements.asScala.flatMap(walk(_, queryTail))
        } else {
          Iterator.empty
        }

      // fast path for the most common array accessor, eg `$.data[0].id`
      case ArrayRandomAccess(index :: Nil) =>
        if (node.getNodeType == ARRAY) {
          // ArrayNode.get returns null when out of bounds
          val child = node.get(if (index < 0) index + node.size else index)
          if (child == null) Iterator.empty else walk(child, queryTail)
        } else {
          Iterator.empty
        }

      case ArraySlice.All =>
        if (node.getNodeType == ARRAY) {
          node.elements.asScala.flatMap(walk(_, queryTail))
        } else {
          Iterator.empty
        }

      case accessor: ArrayAccessor =>
        if (node.getNodeType == ARRAY) {
          selectedIndices(node.size, accessor).map(node.get).flatMap(walk(_, queryTail))
        } else {
          Iterator.empty
        }

      case RecursiveMultiField(names) =>
        recursiveSelect(node, selectedNames(names)).flatMap(walk(_, queryTail))

      case RecursiveArrayAccess(accessor) =>
        recursiveSelect(node, selectedPositions(accessor)).flatMap(walk(_, queryTail))

      case Union(selectors) => selectors.iterator.flatMap(walk1(node, _, queryTail))

      case RecursiveUnion(selectors) =>
        recursiveSelect(node, selectedByUnion(selectors.map(selectedChildren))).flatMap(walk(_, queryTail))

      case RecursiveFilterToken(filterToken) => new RecursiveDataIterator(node).flatMap(applyFilter(_, filterToken)).flatMap(walk(_, queryTail))

      case filterToken: FilterToken => applyFilter(node, filterToken).flatMap(walk(_, queryTail))

      case RecursiveAnyField => new RecursiveNodeIterator(node).flatMap(walk(_, queryTail))
    }

  private[this] def applyFilter(currentNode: JsonNode, filterToken: FilterToken): Iterator[JsonNode] = {
    def first(it: Iterator[JsonNode]): JsonNode = if (it.hasNext) it.next() else MissingNode.getInstance

    // a query or a function that selects nothing resolves to a MissingNode, which comparison operators handle
    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    def evaluateValue(node: JsonNode, value: FilterValue): JsonNode =
      value match {
        case FilterDirectValue(valueNode)  => valueNode
        case SubQuery(subQuery)            => first(walk(node, subQuery))
        case LengthFunction(arg)           => JsonPathFunctions.length(evaluateValue(node, arg))
        case CountFunction(SubQuery(path)) => IntNode.valueOf(walk(node, path).size)
        case ValueFunction(SubQuery(path)) =>
          val it = walk(node, path)
          val firstNode = first(it)
          if (it.hasNext) MissingNode.getInstance else firstNode
      }

    def regexMatches(node: JsonNode, function: RegexFunction): Boolean = {
      val subject = evaluateValue(node, function.subject)
      subject.isTextual && {
        val pattern = function.regex match {
          case FilterDirectValue(_) => function.literalPattern
          case regex                =>
            val regexNode = evaluateValue(node, regex)
            if (regexNode.isTextual) IRegexp.compile(regexNode.textValue) else None
        }
        pattern.exists { p =>
          val matcher = p.matcher(subject.textValue)
          if (function.fullMatch) matcher.matches() else matcher.find()
        }
      }
    }

    // WARNING: this deviates from RFC 9535 on purpose. A filter applied to an object tests the object itself, eg `$.data[?(@.status == 'OK')]` selects
    // `data` if its status is OK, while the RFC tests its member values. To filter the member values of an object, eg an object used as a map, use
    // `$.users.*[?(@.age > 18)]`. Changing this would silently change the results of existing checks, as it depends on the response, not on the expression.
    def elementsToFilter(node: JsonNode): Iterator[JsonNode] =
      node.getNodeType match {
        case ARRAY  => node.elements.asScala
        case OBJECT => Iterator.single(node)
        case _      => Iterator.empty
      }

    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    def evaluateFilter(node: JsonNode, filterToken: FilterToken): Boolean =
      filterToken match {
        case HasFilter(subQuery) =>
          walk(node, subQuery.path).hasNext

        case ComparisonFilter(op, lhs, rhs) =>
          op(evaluateValue(node, lhs), evaluateValue(node, rhs))

        case function: RegexFunction =>
          regexMatches(node, function)

        case BooleanFilter(op, filter1, filter2) =>
          val f1 = evaluateFilter(node, filter1)
          val f2 = evaluateFilter(node, filter2)
          op(f1, f2)

        case NotFilter(filter) =>
          !evaluateFilter(node, filter)
      }

    elementsToFilter(currentNode).filter(evaluateFilter(_, filterToken))
  }

  private[this] def selectedNames(names: List[String]): JsonNode => Map[Int, Int] = {
    val nameCounts = names.groupMapReduce(identity)(_ => 1)(_ + _)
    node =>
      if (node.getNodeType == OBJECT) {
        node.fieldNames.asScala.zipWithIndex.flatMap { case (name, position) => nameCounts.get(name).map(position -> _) }.toMap
      } else {
        Map.empty
      }
  }

  private[this] def selectedChildren(selector: PathToken): JsonNode => Map[Int, Int] =
    selector match {
      case Field(name)             => selectedNames(name :: Nil)
      case accessor: ArrayAccessor => selectedPositions(accessor)
      case AnyField                => node => Iterator.range(0, node.size).map(_ -> 1).toMap
      case _                       => _ => Map.empty
    }

  private[this] def selectedByUnion(selectedCounts: List[JsonNode => Map[Int, Int]]): JsonNode => Map[Int, Int] =
    node =>
      selectedCounts.foldLeft(Map.empty[Int, Int]) { (acc, counts) =>
        counts(node).foldLeft(acc) { case (merged, (position, count)) => merged.updated(position, merged.getOrElse(position, 0) + count) }
      }

  private[this] def selectedPositions(accessor: ArrayAccessor): JsonNode => Map[Int, Int] =
    node =>
      if (node.getNodeType == ARRAY) {
        selectedIndices(node.size, accessor).toList.groupMapReduce(identity)(_ => 1)(_ + _)
      } else {
        Map.empty
      }

  /**
   * The children of the node and of all its descendants that a selector selects, in a single depth-first pass like the other descendant segments: each child is
   * selected as many times as the selector selects it, then its own descendants are visited.
   *
   * @param selectedCounts
   *   for a container, how many times the selector selects each child, by position
   */
  @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
  private[this] def recursiveSelect(node: JsonNode, selectedCounts: JsonNode => Map[Int, Int]): Iterator[JsonNode] =
    if (node.isContainerNode) {
      val counts = selectedCounts(node)
      node.elements.asScala.zipWithIndex.flatMap { case (child, position) =>
        Iterator.fill(counts.getOrElse(position, 0))(child) ++ recursiveSelect(child, selectedCounts)
      }
    } else {
      Iterator.empty
    }

  private[this] def selectedIndices(size: Int, accessor: ArrayAccessor): Iterator[Int] =
    accessor match {
      case ArraySlice.All => Iterator.range(0, size)
      // a slice with a step of 0 selects nothing
      case ArraySlice(start, stop, step) => if (step == 0) Iterator.empty else sliceIndices(size, start, stop, step)
      case ArrayRandomAccess(indices)    =>
        indices.iterator.collect {
          case i if i >= 0 && i < size  => i
          case i if i < 0 && i >= -size => i + size
        }
    }

  private[this] def sliceIndices(size: Int, start: Option[Int], stop: Option[Int], step: Int): Iterator[Int] = {
    def lenRelative(x: Int) = if (x >= 0) x else size + x
    def stepRelative(x: Int) = if (step >= 0) x else -1 - x
    def relative(x: Int) = lenRelative(stepRelative(x))

    val absStart = start match {
      case Some(v) => relative(v)
      case _       => 0
    }
    val absEnd = stop match {
      case Some(v) => relative(v)
      case _       => size
    }
    val absStep = abs(step)

    val indices = if (step < 0) Iterator.range(size - 1, -1, -1) else Iterator.range(0, size)
    val fromStartToEnd = indices.slice(absStart, absEnd)

    if (absStep == 1)
      fromStartToEnd
    else
      fromStartToEnd.zipWithIndex.collect { case (index, position) if position % absStep == 0 => index }
  }
}

private object JsonPathFunctions {
  def length(node: JsonNode): JsonNode =
    node.getNodeType match {
      case STRING         => IntNode.valueOf(node.textValue.codePointCount(0, node.textValue.length))
      case ARRAY | OBJECT => IntNode.valueOf(node.size)
      case _              => MissingNode.getInstance
    }
}
