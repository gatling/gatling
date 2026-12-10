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

package io.gatling.http.util

import com.typesafe.scalalogging.Logger
import org.slf4j.LoggerFactory

/**
 * The logger named after a class, shared by all its instances.
 *
 * For classes that are instantiated on the hot path, such as the states of the WebSocket and SSE state machines, where a new one is created on every
 * transition: StrictLogging and LazyLogging look up and wrap a logger for every instance.
 */
private[http] object ClassLoggers extends ClassValue[Logger] {
  override protected def computeValue(clazz: Class[_]): Logger = Logger(LoggerFactory.getLogger(clazz.getName))
}
