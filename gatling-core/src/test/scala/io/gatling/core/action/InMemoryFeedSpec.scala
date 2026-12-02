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

import io.gatling.commons.util.DefaultClock
import io.gatling.commons.validation._
import io.gatling.core.EmptySession
import io.gatling.core.actor.{ ActorRef, ActorSpec, MockActorRef }
import io.gatling.core.controller.Controller
import io.gatling.core.feeder.{ FeederStrategy, InMemoryFeeder, Record }
import io.gatling.core.session._
import io.gatling.core.session.el._
import io.gatling.core.stats.NoopStatsEngine

class InMemoryFeedSpec extends ActorSpec with EmptySession {
  private val clock = new DefaultClock
  private val Size = 5
  private val Records: IndexedSeq[Record[Int]] = (0 until Size).map(i => Map("value" -> i))

  private def inMemoryFeed(
      strategy: FeederStrategy,
      controller: ActorRef[Controller.Command],
      next: MockActorRef[Session],
      number: Option[Expression[Int]],
      generateJavaCollection: Boolean
  ): InMemoryFeed =
    new InMemoryFeed(
      InMemoryFeeder(Records, None, strategy),
      "feeder",
      number,
      generateJavaCollection,
      "",
      controller,
      NoopStatsEngine,
      clock,
      new ActorDelegatingAction("next", next)
    )

  "InMemoryFeed" should "share the records amongst all the virtual users with queue" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Queue, controller, next, None, generateJavaCollection = false)

    // every feed is from a brand new virtual user, yet they don't start over
    (0 until Size).foreach { i =>
      feed ! emptySession
      next.expectMsgType[Session]().apply("value").as[Int] shouldBe i
    }
    controller.expectNoMsg()
  }

  it should "stop the load generator once the feeder is exhausted" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Queue, controller, next, None, generateJavaCollection = false)

    (0 until Size).foreach { _ =>
      feed ! emptySession
      next.expectMsgType[Session]()
    }
    feed ! emptySession
    next.expectNoMsg()
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
  }

  it should "stop the load generator if the number of records is not strictly positive" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Circular, controller, next, Some("#{n}".el[Int]), generateJavaCollection = false)

    feed ! emptySession.set("n", 0)
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
    feed ! emptySession.set("n", -1)
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
    next.expectNoMsg()
  }

  it should "feed multiple records at once as Seqs" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Circular, controller, next, Some("#{n}".el[Int]), generateJavaCollection = false)

    feed ! emptySession.set("n", 3)
    next.expectMsgType[Session]().apply("value").as[Seq[Int]] shouldBe Seq(0, 1, 2)
    feed ! emptySession.set("n", 3)
    next.expectMsgType[Session]().apply("value").as[Seq[Int]] shouldBe Seq(3, 4, 0)
    controller.expectNoMsg()
  }

  it should "feed multiple records at once as Java Lists for the Java DSL" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Queue, controller, next, Some(_ => 2.success), generateJavaCollection = true)

    feed ! emptySession
    next.expectMsgType[Session]().apply("value").as[ju.List[Int]] shouldBe ju.List.of(0, 1)
  }

  it should "stop the load generator when asking for more records than left with queue" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = inMemoryFeed(FeederStrategy.Queue, controller, next, Some(_ => (Size + 1).success), generateJavaCollection = false)

    feed ! emptySession
    next.expectNoMsg()
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
  }
}
