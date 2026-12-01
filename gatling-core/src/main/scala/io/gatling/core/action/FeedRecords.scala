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

package io.gatling.core.action

import java.{ util => ju }

import io.gatling.core.feeder.Record

import io.github.metarank.cfor._

private[core] object FeedRecords {

  /**
   * Merge multiple records into one single record whose values are the collections of the values of each record, in order.
   *
   * @param records
   *   the records to be merged, only the first n ones are considered
   * @param n
   *   the number of records to be merged
   * @param generateJavaCollection
   *   if values must be Java Lists, for the Java DSL, instead of Scala Seqs
   */
  def merge(records: Array[Record[Any]], n: Int, generateJavaCollection: Boolean): Record[Any] =
    records(0).map { case (key, _) =>
      val values = if (generateJavaCollection) toJavaValues(records, n, key) else toScalaValues(records, n, key)
      key -> values
    }

  private def toJavaValues(records: Array[Record[Any]], n: Int, key: String): ju.List[Any] = {
    val values = new ju.ArrayList[Any](n)
    cfor(0 until n) { j =>
      values.add(records(j)(key))
    }
    values
  }

  private def toScalaValues(records: Array[Record[Any]], n: Int, key: String): Seq[Any] = {
    val values = new Array[Any](n)
    cfor(0 until n) { j =>
      values(j) = records(j)(key)
    }
    values.toSeq
  }
}
