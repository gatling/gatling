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

import java.util.concurrent.ConcurrentHashMap

import io.gatling.commons.model.Credentials
import io.gatling.commons.util.Clock
import io.gatling.core.actor.{ ActorRef, ActorSystem }
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session._
import io.gatling.core.stats.StatsEngine
import io.gatling.jms.protocol.JmsMessageMatcher
import io.gatling.jms.request._

import jakarta.jms.{ Connection, Destination }

final class JmsConnection(
    connection: Connection,
    val credentials: Option[Credentials],
    system: ActorSystem,
    statsEngine: StatsEngine,
    clock: Clock,
    configuration: GatlingConfiguration
) {
  private val sessionPool = new JmsSessionPool(connection)

  private val staticQueues = new ConcurrentHashMap[String, Destination]
  private val staticTopics = new ConcurrentHashMap[String, Destination]

  // called when building the actions, while names are resolved by the virtual users:
  // a JMS session must not be used concurrently, so resolve with the calling thread's own session
  def destination(jmsDestination: JmsDestination): Expression[Destination] =
    jmsDestination match {
      case JmsDestination.TemporaryQueue => sessionPool.jmsSession().createTemporaryQueue().expressionSuccess
      case JmsDestination.TemporaryTopic => sessionPool.jmsSession().createTemporaryTopic().expressionSuccess
      case JmsDestination.Queue(name)    => name.map(n => staticQueues.computeIfAbsent(n, n => sessionPool.jmsSession().createQueue(n)))
      case JmsDestination.Topic(name)    => name.map(n => staticTopics.computeIfAbsent(n, n => sessionPool.jmsSession().createTopic(n)))
    }

  private val producerPool = new JmsProducerPool(sessionPool)

  def producer(destination: Destination, deliveryMode: Int): JmsProducer =
    producerPool.producer(destination, deliveryMode)

  private val trackerPool = new JmsTrackerPool(sessionPool, system, statsEngine, clock, configuration)

  def tracker(destination: Destination, selector: Option[String], listenerThreadCount: Int, messageMatcher: JmsMessageMatcher): ActorRef[JmsTracker.Command] =
    trackerPool.tracker(destination, selector, listenerThreadCount, messageMatcher)

  def close(): Unit = {
    producerPool.close()
    sessionPool.close()
    connection.close()
  }
}
