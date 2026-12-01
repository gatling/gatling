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

import java.util.concurrent.ThreadLocalRandom

import io.gatling.commons.util.Clock
import io.gatling.core.actor.ActorRef
import io.gatling.core.controller.Controller
import io.gatling.core.feeder.{ FeederStrategy, RandomPermutation, Record }
import io.gatling.core.session.{ Expression, Session, SessionPrivateAttributes }
import io.gatling.core.stats.StatsEngine

/**
 * Feeds from a perUser feeder: each virtual user walks the records on its own, only tracking its position in its Session.
 *
 * As a virtual user runs sequentially, there's no concurrent access to its position, so unlike shared feeders, there's no need for an Actor.
 *
 * @param records
 *   the records, shared by all the virtual users, never empty
 * @param cursorName
 *   the base name of the private Session attributes the position is stored into, so that all the Actions built from the same feeder share it
 * @param numberOpt
 *   the number of records to be fed at once, if any, in which case values are collections, even when it resolves to 1
 */
private[core] final class PerUserFeed(
    feederName: String,
    records: Array[Record[Any]],
    strategy: FeederStrategy,
    cursorName: String,
    numberOpt: Option[Expression[Int]],
    generateJavaCollection: Boolean,
    callSiteHint: String,
    controller: ActorRef[Controller.Command],
    override val statsEngine: StatsEngine,
    override val clock: Clock,
    override val next: Action
) extends ExitableAction {
  require(records.nonEmpty, s"perUser feeder $feederName must not be empty")

  override val name: String = feederName

  private val size = records.length
  private val indexKey = SessionPrivateAttributes.generatePrivateAttribute(s"perUserFeeder.$cursorName.index")
  private val keyKey = SessionPrivateAttributes.generatePrivateAttribute(s"perUserFeeder.$cursorName.key")
  private val permutation = if (strategy == FeederStrategy.Shuffle) Some(new RandomPermutation(size)) else None

  override def execute(session: Session): Unit =
    numberOpt match {
      case Some(number) => recover(session)(number(session).map(feed(session, _, multiple = true)))
      case _            => feed(session, 1, multiple = false)
    }

  private def crash(message: String): Unit =
    controller ! Controller.Command.StopLoadGenerator(
      Controller.Command.StopLoadGenerator.Reason.Crash.WellKnown(s"Feeder $feederName$callSiteHint crashed: $message.")
    )

  private def index(session: Session): Int = session.attributes.get(indexKey).fold(0)(_.asInstanceOf[Int])

  private def feed(session: Session, n: Int, multiple: Boolean): Unit =
    if (n <= 0) {
      crash(s"$n is not a valid number of records")
    } else {
      strategy match {
        case FeederStrategy.Random =>
          emit(session, n, multiple, _ => ThreadLocalRandom.current.nextInt(size))

        case FeederStrategy.Circular =>
          val start = index(session)
          emit(
            session.set(indexKey, ((start.toLong + n) % size).toInt),
            n,
            multiple,
            j => ((start.toLong + j) % size).toInt
          )

        case FeederStrategy.Queue | FeederStrategy.Shuffle =>
          val start = index(session)
          if (start.toLong + n > size) {
            crash(s"virtual user #${session.userId} has exhausted the $size records")
          } else {
            val sessionWithIndex = session.set(indexKey, start + n)
            permutation match {
              case Some(perm) =>
                val (key, newSession) = session.attributes.get(keyKey) match {
                  case Some(key) => (key.asInstanceOf[Long], sessionWithIndex)
                  case _         =>
                    val key = ThreadLocalRandom.current.nextLong()
                    (key, sessionWithIndex.set(keyKey, key))
                }
                emit(newSession, n, multiple, j => perm(start + j, key))

              case _ =>
                emit(sessionWithIndex, n, multiple, start + _)
            }
          }
      }
    }

  private def emit(session: Session, n: Int, multiple: Boolean, recordIndex: Int => Int): Unit = {
    val attributes =
      if (multiple) {
        val picked = Array.tabulate(n)(j => records(recordIndex(j)))
        FeedRecords.merge(picked, n, generateJavaCollection)
      } else {
        records(recordIndex(0))
      }
    next ! session.setAll(attributes)
  }
}
