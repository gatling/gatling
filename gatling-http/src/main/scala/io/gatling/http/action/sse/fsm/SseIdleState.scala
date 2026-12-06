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

package io.gatling.http.action.sse.fsm

import io.gatling.core.action.Action
import io.gatling.core.session.Session
import io.gatling.http.action.sse.SseInboundMessage
import io.gatling.http.check.sse.SseMessageCheckSequence

import com.typesafe.scalalogging.StrictLogging

final class SseIdleState(fsm: SseFsm, session: Session) extends SseState(fsm) with StrictLogging {
  import fsm._

  override def onSetCheck(actionName: String, checkSequences: List[SseMessageCheckSequence], session: Session, next: Action): NextSseState = {
    logger.debug(s"Set check $actionName")
    val timestamp = clock.nowMillis

    checkSequences match {
      case SseMessageCheckSequence(timeout, currentCheck :: remainingChecks) :: remainingCheckSequences =>
        logger.debug("Trigger check")
        scheduleTimeout(timeout)
        // [e]
        //
        // [e]
        // the expected messages might have already been received, eg as a consequence of a previous action
        SsePerformingCheckState(
          fsm,
          currentCheck = currentCheck,
          remainingChecks = remainingChecks,
          checkSequenceStart = timestamp,
          remainingCheckSequences,
          session = session,
          next = next
        ).replaySetCheckBuffer()

      case _ =>
        NextSseState(this, () => next ! session)
    }
  }

  override def onSseReceived(event: ServerSentEvent, timestamp: Long): NextSseState = {
    // server push message, just log
    logger.debug(s"Received unmatched event=$event")
    unmatchedInboundMessageBuffer.addOne(SseInboundMessage(timestamp, event.asJsonString))
    setCheckBuffer.add(BufferedServerSentEvent(timestamp, event), timestamp)
    logUnmatchedServerMessage(session)
    NextSseState(this)
  }

  override def onSseStreamConnected(cookies: List[SseResponseCookies], timestamp: Long): NextSseState = {
    logger.debug("SSE Stream reconnected while in Idle state")
    // The cookies set by a reconnection (and its redirects) don't reach the virtual user's session: it has moved on and the FSM no
    // longer owns it. The stream keeps them for its own next reconnections, but doesn't see the cookies the virtual user got since.
    NextSseState(this)
  }

  override def onSseEndOfStream(timestamp: Long): NextSseState = {
    logger.debug("Server notified of end of stream while in Idle state")
    NextSseState(new SseClosedState(fsm))
  }

  override def onClientCloseRequest(actionName: String, session: Session, next: Action): NextSseState = {
    logger.debug("Client requested SSE stream close")
    // [e]
    //
    // [e]
    NextSseState(new SseClosingState(fsm, actionName, session, next, clock.nowMillis), () => stream.closeFromClient())
  }
}
