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

import java.util.concurrent.{ ConcurrentLinkedQueue, CountDownLatch, Executors, TimeUnit }

import scala.jdk.CollectionConverters._

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class InMemoryFeederSpec extends AnyFlatSpecLike with Matchers {
  private val Size = 5
  private val Records: IndexedSeq[Record[Int]] = (0 until Size).map(i => Map("value" -> i))

  private def feeder(strategy: FeederStrategy): InMemoryFeeder = InMemoryFeeder(Records, None, strategy)

  private def values(records: Iterable[Record[Any]]): Seq[Any] = records.map(_("value")).toSeq

  "InMemoryFeeder" should "serve the records in order, once, with queue" in {
    val f = feeder(FeederStrategy.Queue)
    values(f.toSeq) shouldBe (0 until Size)
    f.hasNext shouldBe false
    f.poll() shouldBe null
  }

  it should "serve each record once, in any order, with shuffle" in {
    val f = feeder(FeederStrategy.Shuffle)
    values(f.toSeq).sortBy(_.asInstanceOf[Int]) shouldBe (0 until Size)
    f.poll() shouldBe null
  }

  it should "wrap around with circular" in {
    values(feeder(FeederStrategy.Circular).take(Size * 2 + 1).toSeq) shouldBe (0 until Size) ++ (0 until Size) :+ 0
  }

  it should "never run out with random" in {
    values(feeder(FeederStrategy.Random).take(Size * 3).toSeq).foreach(_.asInstanceOf[Int] should (be >= 0 and be < Size))
  }

  it should "poll multiple records at once, and fail when not enough are left, with queue" in {
    val f = feeder(FeederStrategy.Queue)
    values(f.poll(3)) shouldBe Seq(0, 1, 2)
    f.poll(3) shouldBe null
    f.poll() shouldBe null
  }

  it should "poll multiple records at once, wrapping around, with circular" in {
    val f = feeder(FeederStrategy.Circular)
    values(f.poll(3)) shouldBe Seq(0, 1, 2)
    values(f.poll(3)) shouldBe Seq(3, 4, 0)
  }

  it should "apply the conversion once, upfront" in {
    var calls = 0
    val f = InMemoryFeeder[Int](
      Records,
      Some { record =>
        calls += 1
        record.map { case (k, v) => k -> (v * 10) }
      },
      FeederStrategy.Circular
    )
    calls shouldBe Size
    values(f.take(Size * 2).toSeq) shouldBe ((0 until Size) ++ (0 until Size)).map(_ * 10)
    calls shouldBe Size
  }

  it should "be immediately exhausted when empty, whatever the strategy" in {
    Seq[FeederStrategy](FeederStrategy.Queue, FeederStrategy.Shuffle, FeederStrategy.Circular, FeederStrategy.Random).foreach { strategy =>
      val f = InMemoryFeeder(IndexedSeq.empty[Record[Int]], None, strategy)
      f.hasNext shouldBe false
      f.poll() shouldBe null
      f.poll(2) shouldBe null
    }
  }

  it should "give each record exactly once when polled concurrently with queue" in {
    val size = 100000
    val threads = 8
    val f = InMemoryFeeder((0 until size).map(i => Map("value" -> i)), None, FeederStrategy.Queue)
    val polled = new ConcurrentLinkedQueue[Any]
    val pool = Executors.newFixedThreadPool(threads)
    val start = new CountDownLatch(1)
    try {
      (1 to threads).foreach { _ =>
        pool.execute { () =>
          start.await()
          var record = f.poll()
          while (record != null) {
            polled.add(record("value"))
            record = f.poll()
          }
        }
      }
      start.countDown()
      pool.shutdown()
      pool.awaitTermination(30, TimeUnit.SECONDS) shouldBe true
    } finally {
      pool.shutdownNow()
    }

    polled.asScala.toSeq.map(_.asInstanceOf[Int]).sorted shouldBe (0 until size)
  }
}
