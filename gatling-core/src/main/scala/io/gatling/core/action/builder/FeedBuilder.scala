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

package io.gatling.core.action.builder

import java.{ util => ju }

import scala.jdk.CollectionConverters._

import io.gatling.core.action.{ Action, Feed, FeedActor, FeedMessage, InMemoryFeed, PerUserFeed }
import io.gatling.core.actor.ActorRef
import io.gatling.core.feeder.{ FeederBuilder, InMemoryFeeder, NamedFeederBuilder, Record, SourceFeederBuilder }
import io.gatling.core.session.Expression
import io.gatling.core.structure.ScenarioContext
import io.gatling.core.util.NameGen

private[core] object FeedBuilder {

  /**
   * A feeder shared by all the virtual users, built once per feeder and shared by all the Actions built from it.
   */
  private sealed trait SharedFeeder
  private object SharedFeeder {
    // thread-safe, polled directly by the virtual users
    final class InMemory(val feeder: InMemoryFeeder, val name: String) extends SharedFeeder
    // not thread-safe, eg batched or user provided Iterator, hence wrapped in an Actor
    final class Actor(val ref: ActorRef[FeedMessage]) extends SharedFeeder
  }

  private val Instances = new ju.HashMap[Long, SharedFeeder].asScala
  // records of the perUser feeders, loaded once per feeder and shared by all the Actions built from it
  private val PerUserRecords = new ju.HashMap[Long, Array[Record[Any]]].asScala
}

private[core] final class FeedBuilder(
    feederBuilder: FeederBuilder,
    feederBuilderKey: Long,
    number: Option[Expression[Int]],
    generateJavaCollection: Boolean,
    callSiteHint: String
) extends ActionBuilder
    with NameGen {
  private def newSharedFeeder(ctx: ScenarioContext): FeedBuilder.SharedFeeder = {
    val feederName = feederBuilder match {
      case namedFeederBuilder: NamedFeederBuilder => Some(namedFeederBuilder.name)
      case _                                      => None
    }

    val feeder =
      try {
        feederBuilder()
      } catch {
        case e: IllegalArgumentException =>
          throw new IllegalArgumentException(s"Failed to create feeder $feederName$callSiteHint: ${e.getMessage}.") {
            override def fillInStackTrace(): Throwable = this
          }
      }

    feeder match {
      case inMemory: InMemoryFeeder =>
        new FeedBuilder.SharedFeeder.InMemory(inMemory, feederName.getOrElse(genName("feed")))

      case _ =>
        feeder match {
          case closeable: AutoCloseable => ctx.coreComponents.actorSystem.registerOnTermination(closeable.close())
          case _                        =>
        }

        val props = FeedActor.actor(feeder, genName("feed"), feederName, generateJavaCollection, ctx.coreComponents.controller, callSiteHint)
        new FeedBuilder.SharedFeeder.Actor(ctx.coreComponents.actorSystem.actorOf(props))
    }
  }

  private def loadPerUserRecords(sourceFeederBuilder: SourceFeederBuilder[_]): Array[Record[Any]] =
    try {
      sourceFeederBuilder.perUserRecords().toArray
    } catch {
      case e: IllegalArgumentException =>
        throw new IllegalArgumentException(s"Failed to create feeder ${sourceFeederBuilder.name}$callSiteHint: ${e.getMessage}.") {
          override def fillInStackTrace(): Throwable = this
        }
    }

  override def build(ctx: ScenarioContext, next: Action): Action =
    feederBuilder match {
      case sourceFeederBuilder: SourceFeederBuilder[_] if sourceFeederBuilder.options.perUser =>
        val records = FeedBuilder.PerUserRecords.getOrElseUpdate(feederBuilderKey, loadPerUserRecords(sourceFeederBuilder))
        PerUserFeed(
          sourceFeederBuilder.name,
          records,
          sourceFeederBuilder.options.strategy,
          feederBuilderKey.toString,
          number,
          generateJavaCollection,
          callSiteHint,
          ctx.coreComponents.controller,
          ctx.coreComponents.statsEngine,
          ctx.coreComponents.clock,
          next
        )

      case _ =>
        FeedBuilder.Instances.getOrElseUpdate(feederBuilderKey, newSharedFeeder(ctx)) match {
          case inMemory: FeedBuilder.SharedFeeder.InMemory =>
            new InMemoryFeed(
              inMemory.feeder,
              inMemory.name,
              number,
              generateJavaCollection,
              callSiteHint,
              ctx.coreComponents.controller,
              ctx.coreComponents.statsEngine,
              ctx.coreComponents.clock,
              next
            )
          case actor: FeedBuilder.SharedFeeder.Actor =>
            new Feed(actor.ref, number, ctx.coreComponents.statsEngine, ctx.coreComponents.clock, next)
        }
    }
}
