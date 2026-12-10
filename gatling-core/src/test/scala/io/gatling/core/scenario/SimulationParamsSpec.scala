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

package io.gatling.core.scenario

import io.gatling.commons.stats.assertion.{ Assertion, AssertionPath, Condition, CountMetric, Target }
import io.gatling.core.GatlingModules

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SimulationParamsSpec extends AnyFlatSpecLike with Matchers {
  private val assertion = Assertion(AssertionPath.Global, Target.Count(CountMetric.FailedRequests), Condition.Is(0))

  "requireNoBrowserAssertions" should "refuse the assertions of a simulation that uses gatling-browser" in {
    the[IllegalArgumentException] thrownBy SimulationParams.requireNoBrowserAssertions(List(assertion), Set("http", GatlingModules.Browser)) should have message
      "requirement failed: Assertions are not supported in gatling-browser simulations. Replace assertions(...) with slos(...)."
  }

  it should "accept a simulation that uses gatling-browser without assertions" in {
    noException should be thrownBy SimulationParams.requireNoBrowserAssertions(Nil, Set(GatlingModules.Browser))
  }

  it should "accept the assertions of a simulation without gatling-browser" in {
    noException should be thrownBy SimulationParams.requireNoBrowserAssertions(List(assertion), Set("http"))
  }
}
