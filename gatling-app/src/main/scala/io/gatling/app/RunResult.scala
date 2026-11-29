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

package io.gatling.app

import io.gatling.commons.stats.assertion.Assertion
import io.gatling.core.slo.SloCode

final class RunResult(val runId: String, val hasAssertions: Boolean, private[app] val deprecatedAssertions: Option[DeprecatedAssertions])

/** The assertions of the simulation, to show the SLOs that replace them in the language of the simulation. */
private[app] final class DeprecatedAssertions(val assertions: List[Assertion], val syntax: SloCode.Syntax)
