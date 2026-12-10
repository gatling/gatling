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

package io.gatling.core

object GatlingModules {
  val Browser: String = "browser"

  private val findLoadedClassMethod = {
    val method = classOf[ClassLoader].getDeclaredMethod("findLoadedClass", classOf[String])
    method.setAccessible(true)
    method
  }

  private def isClassLoaded(className: String): Boolean = findLoadedClassMethod.invoke(getClass.getClassLoader, className) != null

  /**
   * Detects the modules that the simulation uses from their loaded classes. Call it after the protocol components are built: they load these classes.
   */
  def detectUsed(): Set[String] =
    Set(
      Option.when(isClassLoaded("io.gatling.http.action.HttpRequestAction"))("http"),
      Option.when(isClassLoaded("io.gatling.http.action.ws.WsAction"))("ws"),
      Option.when(isClassLoaded("io.gatling.http.action.sse.SseAction"))("sse"),
      Option.when(isClassLoaded("io.gatling.jms.protocol.JmsComponents"))("jms"),
      Option.when(isClassLoaded("io.gatling.mqtt.protocol.MqttComponents"))("mqtt"),
      Option.when(isClassLoaded("io.gatling.grpc.protocol.GrpcComponents"))("grpc"),
      Option.when(isClassLoaded("io.gatling.graphql.protocol.GraphQlComponents"))("graphql"),
      Option.when(isClassLoaded("io.gatling.jdbc.protocol.JdbcComponents"))("jdbc"),
      Option.when(isClassLoaded("io.gatling.kafka.protocol.KafkaComponents"))("kafka"),
      Option.when(isClassLoaded("io.gatling.browser.protocol.BrowserComponents"))(Browser),
      Option.when(isClassLoaded("io.gatling.postman.enterprise.Usage"))("postman"),
      Option.when(isClassLoaded("io.github.amerousful.kafka.protocol.KafkaComponents"))("3p-amerousful-kafka"),
      Option.when(isClassLoaded("org.galaxio.gatling.amqp.protocol.AmqpComponents"))("3p-galaxio-amqp"),
      Option.when(isClassLoaded("org.galaxio.gatling.jdbc.protocol.JdbcComponents"))("3p-galaxio-jdbc"),
      Option.when(isClassLoaded("org.galaxio.gatling.kafka.protocol.KafkaComponents"))("3p-galaxio-kafka"),
      Option.when(isClassLoaded("com.github.phisgr.gatling.grpc.protocol.GrpcProtocol$GrpcComponent"))("3p-phisgr-grpc")
    ).flatten
}
