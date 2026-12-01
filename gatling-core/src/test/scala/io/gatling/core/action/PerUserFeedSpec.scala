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
import io.gatling.core.feeder.{ FeederStrategy, Record }
import io.gatling.core.session._
import io.gatling.core.session.el._
import io.gatling.core.stats.NoopStatsEngine

class PerUserFeedSpec extends ActorSpec with EmptySession {
  private val clock = new DefaultClock
  private val Size = 5
  private val Records: Array[Record[Any]] = Array.tabulate(Size)(i => Map("value" -> i))

  private def perUserFeed(
      strategy: FeederStrategy,
      controller: ActorRef[Controller.Command],
      next: MockActorRef[Session],
      number: Option[Expression[Int]],
      generateJavaCollection: Boolean
  ): PerUserFeed =
    new PerUserFeed(
      "feeder",
      Records,
      strategy,
      "cursor",
      number,
      generateJavaCollection,
      "",
      controller,
      NoopStatsEngine,
      clock,
      new ActorDelegatingAction("next", next)
    )

  // feed the same virtual user n times, returning the values and its last Session
  private def walk(feed: PerUserFeed, next: MockActorRef[Session], n: Int): (Seq[Int], Session) =
    (1 to n).foldLeft((Vector.empty[Int], emptySession)) { case ((values, session), _) =>
      feed ! session
      val newSession = next.expectMsgType[Session]()
      (values :+ newSession("value").as[Int], newSession)
    }

  "PerUserFeed" should "have each virtual user walk the records on its own with queue" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Queue, controller, next, None, generateJavaCollection = false)

    walk(feed, next, 3)._1 shouldBe Seq(0, 1, 2)
    // a brand new virtual user starts over
    walk(feed, next, Size)._1 shouldBe (0 until Size)
    controller.expectNoMsg()
  }

  it should "stop the load generator once a virtual user has exhausted the records with queue" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Queue, controller, next, None, generateJavaCollection = false)

    val (_, session) = walk(feed, next, Size)
    feed ! session
    next.expectNoMsg()
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
  }

  it should "start over once a virtual user has walked all the records with circular" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Circular, controller, next, None, generateJavaCollection = false)

    walk(feed, next, Size * 2 + 1)._1 shouldBe (0 until Size) ++ (0 until Size) :+ 0
    controller.expectNoMsg()
  }

  it should "give each record exactly once to each virtual user with shuffle" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Shuffle, controller, next, None, generateJavaCollection = false)

    val (values, session) = walk(feed, next, Size)
    values.sorted shouldBe (0 until Size)

    feed ! session
    next.expectNoMsg()
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
  }

  it should "never run out of records with random" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Random, controller, next, None, generateJavaCollection = false)

    walk(feed, next, Size * 3)._1.foreach(value => value should (be >= 0 and be < Size))
    controller.expectNoMsg()
  }

  it should "feed multiple records at once as Seqs, even when there's only one" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Circular, controller, next, number = Some("#{n}".el[Int]), generateJavaCollection = false)

    feed ! emptySession.set("n", 3)
    val session1 = next.expectMsgType[Session]()
    session1("value").as[Seq[Int]] shouldBe Seq(0, 1, 2)

    feed ! session1.set("n", 3)
    val session2 = next.expectMsgType[Session]()
    session2("value").as[Seq[Int]] shouldBe Seq(3, 4, 0)

    feed ! session2.set("n", 1)
    next.expectMsgType[Session]().apply("value").as[Seq[Int]] shouldBe Seq(1)
    controller.expectNoMsg()
  }

  it should "feed multiple records at once as Java Lists for the Java DSL" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Queue, controller, next, number = Some(_ => 2.success), generateJavaCollection = true)

    feed ! emptySession
    next.expectMsgType[Session]().apply("value").as[ju.List[Int]] shouldBe ju.List.of(0, 1)
  }

  it should "stop the load generator when a virtual user asks for more records than it has left with queue" in {
    val controller = mockActorRef[Controller.Command]("controller")
    val next = mockActorRef[Session]("next")
    val feed = perUserFeed(FeederStrategy.Queue, controller, next, number = Some(_ => (Size + 1).success), generateJavaCollection = false)

    feed ! emptySession
    next.expectNoMsg()
    controller.expectMsgType[Controller.Command.StopLoadGenerator]()
  }
}
