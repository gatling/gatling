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

package io.gatling.core.feeder

import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.atomic.AtomicLong

import scala.collection.AbstractIterator

import io.gatling.commons.util.Arrays

import io.github.metarank.cfor._

private[gatling] object InMemoryFeeder {
  def apply[T](records: IndexedSeq[Record[T]], conversion: Option[Record[T] => Record[Any]], strategy: FeederStrategy): InMemoryFeeder = {
    val convertedRecords: Array[Record[Any]] = conversion match {
      case Some(f) => records.iterator.map(f).toArray
      case _       => records.toArray[Record[Any]]
    }

    if (convertedRecords.isEmpty) {
      // whatever the strategy, an empty feeder is immediately exhausted
      new Queue(convertedRecords)
    } else {
      strategy match {
        case FeederStrategy.Queue    => new Queue(convertedRecords)
        case FeederStrategy.Shuffle  => new Queue(Arrays.shuffle(convertedRecords))
        case FeederStrategy.Circular => new Circular(convertedRecords)
        case FeederStrategy.Random   => new Random(convertedRecords)
      }
    }
  }

  private final class Queue(records: Array[Record[Any]]) extends InMemoryFeeder(records) {
    // Long so that it can't overflow when virtual users keep polling after exhaustion
    private val cursor = new AtomicLong

    override def hasNext: Boolean = cursor.get < recordCount

    override def poll(): Record[Any] = {
      val i = cursor.getAndIncrement()
      if (i < recordCount) records(i.toInt) else null
    }

    override def poll(n: Int): Array[Record[Any]] = {
      val start = cursor.getAndAdd(n)
      if (start + n <= recordCount) {
        val picked = new Array[Record[Any]](n)
        System.arraycopy(records, start.toInt, picked, 0, n)
        picked
      } else {
        null
      }
    }
  }

  private final class Circular(records: Array[Record[Any]]) extends InMemoryFeeder(records) {
    // getAndIncrement/getAndAdd are wait-free, unlike a CAS loop that would wrap around, so we compute modulo instead
    private val cursor = new AtomicLong

    override def hasNext: Boolean = true

    override def poll(): Record[Any] =
      records((cursor.getAndIncrement() % recordCount).toInt)

    override def poll(n: Int): Array[Record[Any]] = {
      val start = cursor.getAndAdd(n)
      val picked = new Array[Record[Any]](n)
      cfor(0 until n) { j =>
        picked(j) = records(((start + j) % recordCount).toInt)
      }
      picked
    }
  }

  private final class Random(records: Array[Record[Any]]) extends InMemoryFeeder(records) {
    override def hasNext: Boolean = true

    override def poll(): Record[Any] =
      records(ThreadLocalRandom.current.nextInt(recordCount))

    override def poll(n: Int): Array[Record[Any]] = {
      val random = ThreadLocalRandom.current
      val picked = new Array[Record[Any]](n)
      cfor(0 until n) { j =>
        picked(j) = records(random.nextInt(recordCount))
      }
      picked
    }
  }
}

/**
 * A Feeder whose records are all loaded in memory.
 *
 * Unlike other Feeders, it's thread-safe: virtual users poll it directly instead of going through a FeedActor. The strategy is resolved at build time, with one
 * implementation per strategy, and polling is wait-free.
 */
private[gatling] sealed abstract class InMemoryFeeder(records: Array[Record[Any]]) extends AbstractIterator[Record[Any]] {
  protected final val recordCount: Int = records.length

  /**
   * @return
   *   the next record, or null if the feeder is exhausted
   */
  def poll(): Record[Any]

  /**
   * @param n
   *   the number of records to poll, strictly positive
   * @return
   *   the next n records, or null if the feeder doesn't have that many records left
   */
  def poll(n: Int): Array[Record[Any]]

  override final def next(): Record[Any] = {
    val record = poll()
    if (record == null) {
      throw new NoSuchElementException("feeder is exhausted")
    }
    record
  }
}
