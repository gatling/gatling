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

package io.gatling.jms.client

import scala.collection.mutable
import scala.concurrent.duration._
import scala.util.control.NonFatal

import io.gatling.commons.stats.{ KO, OK, Status }
import io.gatling.commons.util.Clock
import io.gatling.commons.util.Throwables._
import io.gatling.commons.validation.Failure
import io.gatling.core.action.Action
import io.gatling.core.actor.{ Actor, Behavior }
import io.gatling.core.check.Check
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session.{ Expression, Session }
import io.gatling.core.stats.StatsEngine
import io.gatling.jms._

import jakarta.jms.Message

object JmsTracker {
  def actor(actorName: String, statsEngine: StatsEngine, clock: Clock, configuration: GatlingConfiguration): Actor[Command] =
    new JmsTracker(actorName, statsEngine, clock, configuration.jms.replyTimeoutScanPeriod)

  sealed trait Command

  object Command {
    final case class MessageSent(
        matchId: String,
        sent: Long,
        replyTimeoutInMs: Long,
        checks: List[JmsCheck],
        postChecks: List[Expression[Session]],
        session: Session,
        next: Action,
        requestName: String,
        // the matchId was only known once the message was sent (e.g. JMSMessageID), so the reply may have come first
        registeredAfterSend: Boolean
    ) extends Command

    final case class MessageReceived(
        matchId: String,
        received: Long,
        message: Message
    ) extends Command

    /**
     * The send of a message that was already registered with MessageSent failed
     */
    final case class SendFailed(messageSent: MessageSent, failed: Long, error: String) extends Command

    case object TimeoutScan extends Command
  }
}

/**
 * Bookkeeping actor to correlate request and response JMS messages Once a message is correlated, it publishes to the Gatling core DataWriter
 */
private final class JmsTracker private (actorName: String, statsEngine: StatsEngine, clock: Clock, replyTimeoutScanPeriod: FiniteDuration)
    extends Actor[JmsTracker.Command](actorName) {

  import JmsTracker.Command._

  private val sentMessages = mutable.HashMap.empty[String, MessageSent]
  private val timedOutMessages = mutable.ArrayBuffer.empty[MessageSent]
  // When the matchId is only known once the message was sent (e.g. JMSMessageID), MessageSent is only registered after the send, so a fast reply can come first.
  // Keep unmatched replies for at least one scan period so they can be matched when such a MessageSent comes in. Only those look them up: a request registered
  // before its send can't have been replied to yet, so an unmatched reply with its matchId is a late or duplicate reply to an earlier request with the same id.
  private val unmatchedReplies = mutable.HashMap.empty[String, MessageReceived]
  private val expiredUnmatchedReplies = mutable.ArrayBuffer.empty[String]
  private var periodicTimeoutScanTriggered = false

  private def triggerPeriodicTimeoutScan(): Unit =
    if (!periodicTimeoutScanTriggered) {
      periodicTimeoutScanTriggered = true
      scheduler.scheduleAtFixedRate(replyTimeoutScanPeriod) {
        self ! TimeoutScan
      }
    }

  override def init(): Behavior[JmsTracker.Command] = {
    // message was sent; add the timestamps to the map
    case messageSent: MessageSent =>
      if (sentMessages.contains(messageSent.matchId)) {
        // never overwrite an in-flight request, otherwise its virtual user would be lost
        executeNext(
          messageSent.session.markAsFailed,
          messageSent.sent,
          clock.nowMillis,
          KO,
          messageSent.next,
          messageSent.requestName,
          Some(s"Duplicate matchId ${messageSent.matchId}: another request with the same id is already waiting for a reply")
        )
      } else {
        (if (messageSent.registeredAfterSend) unmatchedReplies.remove(messageSent.matchId) else None) match {
          case Some(reply) =>
            processMessageOnEventLoop(messageSent, reply)
          case _ =>
            sentMessages += messageSent.matchId -> messageSent
            if (messageSent.replyTimeoutInMs > 0) {
              triggerPeriodicTimeoutScan()
            }
        }
      }
      stay

    // message was received; publish stats and remove from the hashmap
    case reply: MessageReceived =>
      sentMessages.remove(reply.matchId) match {
        case Some(messageSent) => processMessageOnEventLoop(messageSent, reply)
        case _                 =>
          // either the reply came before its MessageSent, or the request already timed out, or the reply is a duplicate
          unmatchedReplies += reply.matchId -> reply
          triggerPeriodicTimeoutScan()
      }
      stay

    case SendFailed(messageSent, failed, error) =>
      // only if it's still in flight: a duplicate matchId was already failed, and the entry would then be another request's
      if (sentMessages.get(messageSent.matchId).exists(_ eq messageSent)) {
        sentMessages.remove(messageSent.matchId)
        executeNext(messageSent.session.markAsFailed, messageSent.sent, failed, KO, messageSent.next, messageSent.requestName, Some(error))
      }
      stay

    case TimeoutScan =>
      val now = clock.nowMillis
      sentMessages.valuesIterator.foreach { message =>
        val replyTimeoutInMs = message.replyTimeoutInMs
        if (replyTimeoutInMs > 0 && (now - message.sent) > replyTimeoutInMs) {
          timedOutMessages += message
        }
      }

      for (MessageSent(matchId, sent, replyTimeoutInMs, _, _, session, next, requestName, _) <- timedOutMessages) {
        sentMessages.remove(matchId)
        executeNext(session.markAsFailed, sent, now, KO, next, requestName, Some(s"Reply timeout after $replyTimeoutInMs ms"))
      }
      timedOutMessages.clear()

      unmatchedReplies.foreachEntry { (matchId, reply) =>
        if (now - reply.received > replyTimeoutScanPeriod.toMillis) {
          expiredUnmatchedReplies += matchId
        }
      }
      expiredUnmatchedReplies.foreach(unmatchedReplies.remove)
      expiredUnmatchedReplies.clear()
      stay
  }

  private def executeNext(
      session: Session,
      sent: Long,
      received: Long,
      status: Status,
      next: Action,
      requestName: String,
      message: Option[String]
  ): Unit = {
    statsEngine.logResponse(session.scenario, session.groups, requestName, sent, received, status, None, message)
    next ! session.logGroupRequestTimings(sent, received)
  }

  /**
   * The tracker only matches replies with their requests: the checks, the potentially costly part, run on the virtual user's event loop, where it will move on
   * anyway, so the replies to the requests of all the virtual users sharing this tracker aren't checked one at a time on the tracker's thread. The request was
   * already removed from the in-flight ones, so it can't time out concurrently.
   */
  private def processMessageOnEventLoop(messageSent: MessageSent, reply: MessageReceived): Unit = {
    val eventLoop = messageSent.session.eventLoop
    if (eventLoop.inEventLoop) {
      processMessage(messageSent, reply)
    } else if (!eventLoop.isShutdown) {
      eventLoop.execute(() => processMessage(messageSent, reply))
    }
  }

  /**
   * Processes a matched message
   */
  private def processMessage(messageSent: MessageSent, reply: MessageReceived): Unit = {
    import messageSent._
    // the entry was already removed, so the virtual user would be lost if this threw
    val outcome =
      try {
        // run all the checks, advise the Gatling API that it is complete and move to next
        val (checkedSession, checkError) = Check.applyChecks(CachingMessage(reply.message), session, checks)
        Check.applyPostChecks(checkedSession, checkError, postChecks)
      } catch {
        case NonFatal(e) =>
          logger.error(s"Failed to process the reply to $requestName", e)
          (session, Some(Failure(s"Failed to process the reply: ${e.detailedMessage}")))
      }

    // only defensive: when the reply came before MessageSent, sent was still taken before the send, so before the reply was received
    val received = math.max(reply.received, sent)
    outcome match {
      case (newSession, Some(Failure(errorMessage))) => executeNext(newSession.markAsFailed, sent, received, KO, next, requestName, Some(errorMessage))
      case (newSession, _)                           => executeNext(newSession, sent, received, OK, next, requestName, None)
    }
  }
}
