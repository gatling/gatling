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

import io.gatling.commons.util.Clock
import io.gatling.core.actor.ActorRef
import io.gatling.core.controller.Controller
import io.gatling.core.feeder.InMemoryFeeder
import io.gatling.core.session.{ Expression, Session }
import io.gatling.core.stats.StatsEngine

/**
 * Feeds from a shared [[InMemoryFeeder]]. As such a feeder is thread-safe, the virtual user polls it directly, instead of sending a message to a FeedActor and
 * hopping to another thread.
 */
private[core] final class InMemoryFeed(
    feeder: InMemoryFeeder,
    feederName: String,
    numberOpt: Option[Expression[Int]],
    generateJavaCollection: Boolean,
    callSiteHint: String,
    controller: ActorRef[Controller.Command],
    override val statsEngine: StatsEngine,
    override val clock: Clock,
    override val next: Action
) extends ExitableAction {

  override val name: String = feederName

  private def crash(message: String): Unit =
    controller ! Controller.Command.StopLoadGenerator(
      Controller.Command.StopLoadGenerator.Reason.Crash.WellKnown(s"Feeder $feederName$callSiteHint crashed: $message.")
    )

  private def feedSingle(session: Session): Unit = {
    val record = feeder.poll()
    if (record == null) {
      crash(FeedActor.EmptyFeederMessage)
    } else {
      next ! session.setAll(record)
    }
  }

  private def feedMultiple(session: Session, n: Int): Unit =
    if (n <= 0) {
      crash(s"$n is not a valid number of records")
    } else {
      val records = feeder.poll(n)
      if (records == null) {
        crash(FeedActor.EmptyFeederMessage)
      } else {
        next ! session.setAll(FeedRecords.merge(records, n, generateJavaCollection))
      }
    }

  // resolved once here instead of on every feed
  private val executeF: Session => Unit =
    numberOpt match {
      case Some(number) => session => recover(session)(number(session).map(feedMultiple(session, _)))
      case _            => feedSingle
    }

  override def execute(session: Session): Unit = executeF(session)
}
