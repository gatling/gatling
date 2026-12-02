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
import java.util.concurrent.ThreadLocalRandom

import io.gatling.commons.util.Clock
import io.gatling.core.actor.ActorRef
import io.gatling.core.controller.Controller
import io.gatling.core.feeder.{ FeederStrategy, RandomPermutation, Record }
import io.gatling.core.session.{ Expression, Session, SessionPrivateAttributes }
import io.gatling.core.stats.StatsEngine

import io.github.metarank.cfor._

private[core] object PerUserFeed {

  /**
   * @param records
   *   the records, shared by all the virtual users, must not be empty
   * @param cursorName
   *   the base name of the private Session attributes the position is stored into, so that all the Actions built from the same feeder share it
   * @param numberOpt
   *   the number of records to be fed at once, if any, in which case values are collections, even when it resolves to 1
   */
  def apply(
      feederName: String,
      records: Array[Record[Any]],
      strategy: FeederStrategy,
      cursorName: String,
      numberOpt: Option[Expression[Int]],
      generateJavaCollection: Boolean,
      callSiteHint: String,
      controller: ActorRef[Controller.Command],
      statsEngine: StatsEngine,
      clock: Clock,
      next: Action
  ): PerUserFeed = {
    require(records.nonEmpty, s"perUser feeder $feederName must not be empty")
    val params = new Params(feederName, records, cursorName, numberOpt, generateJavaCollection, callSiteHint, controller, statsEngine, clock, next)
    // the strategy is resolved once here instead of on every feed
    strategy match {
      case FeederStrategy.Queue =>
        new Queue(params)
      case FeederStrategy.Shuffle =>
        new Shuffle(params)
      case FeederStrategy.Circular =>
        new Circular(params)
      case FeederStrategy.Random =>
        new Random(params)
    }
  }

  private[action] final class Params(
      val feederName: String,
      val records: Array[Record[Any]],
      val cursorName: String,
      val numberOpt: Option[Expression[Int]],
      val generateJavaCollection: Boolean,
      val callSiteHint: String,
      val controller: ActorRef[Controller.Command],
      val statsEngine: StatsEngine,
      val clock: Clock,
      val next: Action
  )

  private final class Queue(params: Params) extends PerUserFeed(params) {
    override protected def feed(session: Session, n: Int, multiple: Boolean): Unit = {
      val start = index(session)
      if (start.toLong + n > size) {
        exhausted(session)
      } else {
        val record = if (multiple) merge(ju.Arrays.copyOfRange(records, start, start + n)) else records(start)
        next ! update(session, record, start + n)
      }
    }
  }

  private final class Shuffle(params: Params) extends PerUserFeed(params) {
    private val keyKey = SessionPrivateAttributes.generatePrivateAttribute(s"perUserFeeder.${params.cursorName}.key")
    private val permutation = new RandomPermutation(size)

    private def pick(start: Int, n: Int, key: Long, multiple: Boolean): Record[Any] =
      if (multiple) {
        val picked = new Array[Record[Any]](n)
        cfor(0 until n) { j =>
          picked(j) = records(permutation(start + j, key))
        }
        merge(picked)
      } else {
        records(permutation(start, key))
      }

    override protected def feed(session: Session, n: Int, multiple: Boolean): Unit = {
      val start = index(session)
      if (start.toLong + n > size) {
        exhausted(session)
      } else {
        session.attributes.get(keyKey) match {
          case Some(key: Long) =>
            next ! update(session, pick(start, n, key, multiple), start + n)
          case _ =>
            // first feed of this virtual user: draw its permutation
            val key = ThreadLocalRandom.current.nextLong()
            next ! update(session, pick(start, n, key, multiple), start + n).set(keyKey, key)
        }
      }
    }
  }

  private final class Circular(params: Params) extends PerUserFeed(params) {
    override protected def feed(session: Session, n: Int, multiple: Boolean): Unit = {
      var i = index(session)
      val record =
        if (multiple) {
          val picked = new Array[Record[Any]](n)
          cfor(0 until n) { j =>
            picked(j) = records(i)
            i += 1
            if (i == size) i = 0
          }
          merge(picked)
        } else {
          val r = records(i)
          i += 1
          if (i == size) i = 0
          r
        }
      next ! update(session, record, i)
    }
  }

  private final class Random(params: Params) extends PerUserFeed(params) {
    override protected def feed(session: Session, n: Int, multiple: Boolean): Unit = {
      val random = ThreadLocalRandom.current
      val record =
        if (multiple) {
          val picked = new Array[Record[Any]](n)
          cfor(0 until n) { j =>
            picked(j) = records(random.nextInt(size))
          }
          merge(picked)
        } else {
          records(random.nextInt(size))
        }
      // no position to track
      next ! session.setAll(record)
    }
  }
}

/**
 * Feeds from a perUser feeder: each virtual user walks the records on its own, only tracking its position in its Session.
 *
 * As a virtual user runs sequentially, there's no concurrent access to its position, so unlike shared feeders, there's no need for an Actor.
 *
 * There's one implementation per strategy, resolved at build time, so that feeding doesn't have to dispatch on the strategy nor allocate a function to compute
 * the indices of the records.
 */
private[core] sealed abstract class PerUserFeed(params: PerUserFeed.Params) extends ExitableAction {
  override val statsEngine: StatsEngine = params.statsEngine
  override val clock: Clock = params.clock
  override val next: Action = params.next
  override val name: String = params.feederName

  protected val records: Array[Record[Any]] = params.records
  protected val size: Int = records.length
  private val numberOpt = params.numberOpt
  private val generateJavaCollection = params.generateJavaCollection
  private val indexKey = SessionPrivateAttributes.generatePrivateAttribute(s"perUserFeeder.${params.cursorName}.index")

  override def execute(session: Session): Unit =
    numberOpt match {
      case Some(number) =>
        recover(session)(number(session).map { n =>
          if (n <= 0) {
            crash(s"$n is not a valid number of records")
          } else {
            feed(session, n, multiple = true)
          }
        })
      case _ => feed(session, 1, multiple = false)
    }

  /**
   * @param n
   *   the number of records to feed, strictly positive
   * @param multiple
   *   if the records must be merged into collections, otherwise n is 1
   */
  protected def feed(session: Session, n: Int, multiple: Boolean): Unit

  protected final def index(session: Session): Int = session.attributes.getOrElse(indexKey, 0).asInstanceOf[Int]

  protected final def merge(picked: Array[Record[Any]]): Record[Any] = FeedRecords.merge(picked, picked.length, generateJavaCollection)

  // one single Session copy for both the record and the new position
  protected final def update(session: Session, record: Record[Any], newIndex: Int): Session =
    session.copy(attributes = session.attributes ++ record + (indexKey -> newIndex))

  protected final def exhausted(session: Session): Unit =
    crash(s"virtual user #${session.userId} has exhausted the $size records")

  private def crash(message: String): Unit =
    params.controller ! Controller.Command.StopLoadGenerator(
      Controller.Command.StopLoadGenerator.Reason.Crash.WellKnown(s"Feeder ${params.feederName}${params.callSiteHint} crashed: $message.")
    )
}
