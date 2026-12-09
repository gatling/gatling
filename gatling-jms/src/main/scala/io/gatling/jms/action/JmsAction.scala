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

import scala.concurrent.duration.FiniteDuration
import scala.util.control.NonFatal

import io.gatling.commons.validation._
import io.gatling.core.action.RequestAction
import io.gatling.core.actor.ActorRef
import io.gatling.core.controller.throttle.Throttler
import io.gatling.core.session._
import io.gatling.core.util.NameGen
import io.gatling.jms.client.{ JmsConnection, JmsConnectionPool, JmsProducer }
import io.gatling.jms.protocol.JmsProtocol
import io.gatling.jms.request._

import jakarta.jms.{ Message, MessageProducer }

/**
 * @param before
 *   runs before the send
 * @param after
 *   runs once the send succeeded
 * @param onSendFailure
 *   runs instead of after when the send threw, and must move the virtual user to the next action
 */
final class Around(before: () => Unit, after: () => Unit, onSendFailure: Throwable => Unit) {
  def apply(f: => Any): Unit = {
    before()
    val sent =
      try {
        f
        true
      } catch {
        case NonFatal(e) =>
          onSendFailure(e)
          false
      }
    if (sent) {
      after()
    }
  }
}

object JmsAction {
  private val MinPriority = 0
  private val MaxPriority = 9
}

abstract class JmsAction(
    attributes: JmsAttributes,
    protocol: JmsProtocol,
    pool: JmsConnectionPool,
    throttler: Option[ActorRef[Throttler.Command]]
) extends RequestAction
    with JmsLogging
    with NameGen {
  override val requestName: Expression[String] = attributes.requestName

  protected val jmsConnection: JmsConnection = pool.jmsConnection(protocol.connectionFactory, protocol.credentials)
  private val jmsDestination = jmsConnection.destination(attributes.destination)

  override def sendRequest(session: Session): Validation[Unit] =
    for {
      reqName <- requestName(session)
      jmsType <- resolveOptionalExpression(attributes.jmsType, session)
      correlationId <- resolveOptionalExpression(attributes.correlationId, session)
      priority <- resolvePriority(session)
      timeToLive <- resolveOptionalExpression(attributes.timeToLive, session)
      props <- resolveProperties(attributes.messageProperties, session)
      resolvedJmsDestination <- jmsDestination(session)
      JmsProducer(jmsSession, producer) = jmsConnection.producer(resolvedJmsDestination, protocol.deliveryMode)
      message <- attributes.message.jmsMessage(session, jmsSession)
      _ = {
        props.foreachEntry((key, value) => message.setObjectProperty(key, value))
        jmsType.foreach(message.setJMSType)
        correlationId.foreach(message.setJMSCorrelationID)
      }
      around <- aroundSend(reqName, session, message)
    } yield throttler match {
      case Some(th) => th ! Throttler.Command.ThrottledRequest(session.scenario, () => around(send(producer, message, priority, timeToLive)))
      case _        => around(send(producer, message, priority, timeToLive))
    }

  private def resolvePriority(session: Session): Validation[Option[Int]] =
    resolveOptionalExpression(attributes.priority, session).flatMap {
      case Some(priority) if priority < JmsAction.MinPriority || priority > JmsAction.MaxPriority =>
        s"JMS priority must be between ${JmsAction.MinPriority} and ${JmsAction.MaxPriority}, got $priority".failure
      case other => other.success
    }

  private def send(producer: MessageProducer, message: Message, priority: Option[Int], timeToLive: Option[FiniteDuration]): Unit =
    producer.send(
      message,
      protocol.deliveryMode,
      priority.getOrElse(Message.DEFAULT_PRIORITY),
      timeToLive.fold(Message.DEFAULT_TIME_TO_LIVE)(_.toMillis)
    )

  private def resolveProperties(
      properties: Map[Expression[String], Expression[Any]],
      session: Session
  ): Validation[Map[String, Any]] =
    properties.foldLeft(Map.empty[String, Any].success) { case (resolvedProperties, (key, value)) =>
      for {
        key <- key(session)
        value <- value(session)
        resolvedProperties <- resolvedProperties
      } yield resolvedProperties + (key -> value)
    }

  protected def aroundSend(requestName: String, session: Session, message: Message): Validation[Around]
}
