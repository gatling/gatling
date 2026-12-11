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

package io.gatling.core.assertion

import io.gatling.commons.stats.assertion.AssertionPath
import io.gatling.core.config.GatlingConfiguration

trait AssertionSupport {
  implicit def string2PathParts(string: String): AssertionPathParts =
    AssertionPathParts(List(string))

  @deprecated("Use slos(...) with slo instead, for example slo.requests", "3.17.0")
  def global(implicit configuration: GatlingConfiguration): AssertionWithPath = new AssertionWithPath(AssertionPath.Global, configuration)

  @deprecated("Use slos(...) with slo instead, for example slo.forEachRequest", "3.17.0")
  def forAll(implicit configuration: GatlingConfiguration): AssertionWithPath = new AssertionWithPath(AssertionPath.ForAll, configuration)

  @deprecated("Use slos(...) with slo instead, for example slo.request or slo.group", "3.17.0")
  def details(pathParts: AssertionPathParts)(implicit configuration: GatlingConfiguration): AssertionWithPath =
    new AssertionWithPath(AssertionPath.Details(pathParts.parts), configuration)
}
