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

package io.gatling.core.slo

import io.gatling.shared.model.{ slo => model }
import io.gatling.shared.model.slo.{ SloCondition, SloMeasure, SloPeriod, SloScope, SloSeverity, SloStat, SloStatus }

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SloDslSpec extends AnyFlatSpecLike with Matchers {

  "The SLO DSL" should "build an SLO on the whole run that fails the run" in {
    Slo.requests.errorRatio.lt(1).definition shouldBe
      model.Slo(SloScope.Requests, SloMeasure.Percent(SloStatus.Ko), SloCondition.Lt(1), SloPeriod.WholeRun, 100, SloSeverity.Fail)
  }

  it should "split a request path into its groups and its name" in {
    Slo.request("Checkout", "Payment", "Pay").count.gte(10).definition.scope shouldBe SloScope.Request(List("Checkout", "Payment"), "Pay")
    Slo.request("Home").count.gte(10).definition.scope shouldBe SloScope.Request(Nil, "Home")
  }

  it should "check the SLO in every minute, and fail the run when the SLO is not met" in {
    val slo = Slo.group("Checkout").activeTime.percentile(95).lt(500).inEveryMinute.definition
    slo.scope shouldBe SloScope.Group(List("Checkout"))
    slo.measure shouldBe SloMeasure.ActiveTime(SloStat.Percentile(95))
    slo.period shouldBe SloPeriod.EveryMinute
    slo.requiredPercent shouldBe 100
    slo.severity shouldBe SloSeverity.Fail
  }

  it should "check the SLO in a percentage of the minutes" in {
    val slo = Slo.requests.errorRatio.lt(1).inPercentOfMinutes(95).definition
    slo.period shouldBe SloPeriod.EveryMinute
    slo.requiredPercent shouldBe 95
  }
}
