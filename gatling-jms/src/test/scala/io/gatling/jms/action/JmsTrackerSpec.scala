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

package io.gatling.jms.action

import io.gatling.commons.stats.{ KO, OK }
import io.gatling.commons.util.DefaultClock
import io.gatling.core.{ CoreDsl, EmptySession }
import io.gatling.core.action.ActorDelegatingAction
import io.gatling.core.actor.ActorSpec
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session.Session
import io.gatling.jms._
import io.gatling.jms.client.JmsTracker

import io.netty.channel.DefaultEventLoop
import jakarta.jms.MapMessage

class JmsTrackerSpec extends ActorSpec with CoreDsl with JmsDsl with MockMessage with EmptySession {
  override val configuration: GatlingConfiguration = GatlingConfiguration.loadForTest()

  private val clock = new DefaultClock

  "JmsRequestTrackerActor" should "pass to next to next actor when matching message is received" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "success",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))

    val nextSession = nextActor.expectMsgType[Session]()

    nextSession shouldBe emptySession
    val expected = MockStatsEngine.Message.Response(emptySession.scenario, Nil, "success", 15, 30, OK, None, None)
    statsEngine.messages should contain(expected)
  }

  it should "pass KO to next actor when check fails" in {
    val failedCheck = simpleCheck(_ => false)
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      List(failedCheck),
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "failure",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))

    val nextSession = nextActor.expectMsgType[Session]()

    nextSession shouldBe emptySession.markAsFailed
    val expected = MockStatsEngine.Message.Response(emptySession.scenario, Nil, "failure", 15, 30, KO, None, Some("JMS check failed"))
    statsEngine.messages should contain(expected)
  }

  it should "pass updated session to next actor if modified by checks" in {
    val check: JmsCheck = xpath("/id").saveAs("id")
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      List(check),
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "updated",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("<id>5</id>"))

    val nextSession = nextActor.expectMsgType[Session]()

    nextSession shouldBe emptySession.set("id", "5")
    val expected = MockStatsEngine.Message.Response(emptySession.scenario, Nil, "updated", 15, 30, OK, None, None)
    statsEngine.messages should contain(expected)
  }

  it should "pass information to session about response time in case group are used" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    val groupSession = emptySession.enterGroup("group", clock.nowMillis)
    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      groupSession,
      new ActorDelegatingAction("next", nextActor),
      "logGroupResponse",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("group"))

    val newSession = groupSession.logGroupRequestTimings(15, 30)
    val nextSession1 = nextActor.expectMsgType[Session]()

    val failedCheck = simpleCheck(_ => false)
    tracker ! JmsTracker.Command.MessageSent(
      "2",
      25,
      0,
      List(failedCheck),
      Nil,
      newSession,
      new ActorDelegatingAction("next", nextActor),
      "logGroupResponse",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("2", 50, textMessage("group"))

    val nextSession2 = nextActor.expectMsgType[Session]()

    nextSession1 shouldBe newSession
    nextSession2 shouldBe newSession.logGroupRequestTimings(25, 50).markAsFailed
  }

  it should "fail the new request and keep the in-flight one when matchId is a duplicate" in {
    val statsEngine = new MockStatsEngine
    val firstActor = mockActorRef[Session]("first")
    val secondActor = mockActorRef[Session]("second")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("first", firstActor),
      "first",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageSent(
      "1",
      20,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("second", secondActor),
      "second",
      registeredAfterSend = false
    )

    secondActor.expectMsgType[Session]() shouldBe emptySession.markAsFailed

    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))

    firstActor.expectMsgType[Session]() shouldBe emptySession
    statsEngine.messages should contain(MockStatsEngine.Message.Response(emptySession.scenario, Nil, "first", 15, 30, OK, None, None))
    statsEngine.messages.collect { case r: MockStatsEngine.Message.Response if r.requestName == "second" => r.status } shouldBe Seq(KO)
  }

  it should "match a reply received before its request was registered" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    // with the JMSMessageID matcher, the request is only registered once it was sent, so a fast reply can come first
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))
    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "early",
      registeredAfterSend = true
    )

    nextActor.expectMsgType[Session]() shouldBe emptySession
    statsEngine.messages should contain(MockStatsEngine.Message.Response(emptySession.scenario, Nil, "early", 15, 30, OK, None, None))
  }

  it should "never report a reply received before its request as received before it was sent" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageReceived("1", 10, textMessage("test"))
    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "early",
      registeredAfterSend = true
    )

    nextActor.expectMsgType[Session]()
    statsEngine.messages should contain(MockStatsEngine.Message.Response(emptySession.scenario, Nil, "early", 15, 15, OK, None, None))
  }

  it should "not match a reply received before a request registered before its send" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    // e.g. a late or duplicate reply to an earlier request with the same correlation id
    tracker ! JmsTracker.Command.MessageReceived("1", 10, textMessage("stale"))
    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "beforeSend",
      registeredAfterSend = false
    )
    nextActor.expectNoMsg()

    // still in flight: matched by its own reply
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))
    nextActor.expectMsgType[Session]() shouldBe emptySession
    statsEngine.messages should contain(MockStatsEngine.Message.Response(emptySession.scenario, Nil, "beforeSend", 15, 30, OK, None, None))
  }

  it should "fail a request whose send failed, and not time it out later" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    val sent = JmsTracker.Command.MessageSent(
      "1",
      15,
      1,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "sendFailed",
      registeredAfterSend = false
    )
    tracker ! sent
    tracker ! JmsTracker.Command.SendFailed(sent, 20, "Failed to send message: boom")

    nextActor.expectMsgType[Session]() shouldBe emptySession.markAsFailed
    statsEngine.messages should contain(
      MockStatsEngine.Message.Response(emptySession.scenario, Nil, "sendFailed", 15, 20, KO, None, Some("Failed to send message: boom"))
    )
    // the 1 ms reply timeout would have fired by now if the request was still tracked
    @SuppressWarnings(Array("org.wartremover.warts.ThreadSleep"))
    def waitForTimeoutScans(): Unit = Thread.sleep((configuration.jms.replyTimeoutScanPeriod * 2).toMillis)
    waitForTimeoutScans()
    nextActor.expectNoMsg()
  }

  it should "not fail the in-flight request when the send of a duplicate failed" in {
    val statsEngine = new MockStatsEngine
    val firstActor = mockActorRef[Session]("first")
    val secondActor = mockActorRef[Session]("second")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("first", firstActor),
      "first",
      registeredAfterSend = false
    )
    val duplicate = JmsTracker.Command.MessageSent(
      "1",
      20,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("second", secondActor),
      "second",
      registeredAfterSend = false
    )
    tracker ! duplicate
    secondActor.expectMsgType[Session]() shouldBe emptySession.markAsFailed

    tracker ! JmsTracker.Command.SendFailed(duplicate, 25, "Failed to send message: boom")
    tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))

    firstActor.expectMsgType[Session]() shouldBe emptySession
    secondActor.expectNoMsg()
  }

  it should "process replies that are neither text nor bytes messages" in {
    val statsEngine = new MockStatsEngine
    val nextActor = mockActorRef[Session]("next")
    val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

    tracker ! JmsTracker.Command.MessageSent(
      "1",
      15,
      0,
      Nil,
      Nil,
      emptySession,
      new ActorDelegatingAction("next", nextActor),
      "map",
      registeredAfterSend = false
    )
    tracker ! JmsTracker.Command.MessageReceived("1", 30, mock[MapMessage])

    nextActor.expectMsgType[Session]() shouldBe emptySession
    statsEngine.messages should contain(MockStatsEngine.Message.Response(emptySession.scenario, Nil, "map", 15, 30, OK, None, None))
  }

  it should "check replies on the virtual user's event loop, not on the tracker's thread" in {
    val eventLoop = new DefaultEventLoop()
    try {
      val eventLoopThread = eventLoop.submit[Thread](() => Thread.currentThread()).get()
      @volatile var checkThread: Thread = null
      val recordingCheck = simpleCheck { _ =>
        checkThread = Thread.currentThread()
        true
      }
      val session = Session("Scenario", 0, eventLoop)
      val statsEngine = new MockStatsEngine
      val nextActor = mockActorRef[Session]("next")
      val tracker = actorSystem.actorOf(JmsTracker.actor("jms-tracker", statsEngine, clock, configuration))

      tracker ! JmsTracker.Command.MessageSent(
        "1",
        15,
        0,
        List(recordingCheck),
        Nil,
        session,
        new ActorDelegatingAction("next", nextActor),
        "eventLoop",
        registeredAfterSend = false
      )
      tracker ! JmsTracker.Command.MessageReceived("1", 30, textMessage("test"))

      nextActor.expectMsgType[Session]() shouldBe session
      checkThread shouldBe eventLoopThread
    } finally {
      eventLoop.shutdownGracefully()
    }
  }
}
