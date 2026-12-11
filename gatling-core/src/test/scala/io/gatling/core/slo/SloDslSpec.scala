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

import io.gatling.core.Predef.slo
import io.gatling.shared.model.{ slo => model }
import io.gatling.shared.model.slo.{ BrowserFilter, SloCondition, SloMeasure, SloPeriod, SloScope, SloSeverity, SloStat, SloStatus, WebVital }

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SloDslSpec extends AnyFlatSpecLike with Matchers {

  "The SLO DSL" should "build an SLO on the whole run that fails the run" in {
    slo.requests.errorRatio.lt(1).definition shouldBe
      model.Slo(SloScope.Requests, SloMeasure.Percent(SloStatus.Ko), SloCondition.Lt(1), SloPeriod.WholeRun, 100, SloSeverity.Fail)
  }

  it should "split a request path into its groups and its name" in {
    slo.request("Checkout", "Payment", "Pay").count.gte(10).definition.scope shouldBe SloScope.Request(List("Checkout", "Payment"), "Pay")
    slo.request("Home").count.gte(10).definition.scope shouldBe SloScope.Request(Nil, "Home")
  }

  it should "check the SLO in every minute, and fail the run when the SLO is not met" in {
    val definition = slo.group("Checkout").activeTime.percentile(95).lt(500).inEveryMinute.definition
    definition.scope shouldBe SloScope.Group(List("Checkout"))
    definition.measure shouldBe SloMeasure.ActiveTime(SloStat.Percentile(95))
    definition.period shouldBe SloPeriod.EveryMinute
    definition.requiredPercent shouldBe 100
    definition.severity shouldBe SloSeverity.Fail
  }

  it should "check the SLO in a percentage of the minutes" in {
    val definition = slo.requests.errorRatio.lt(1).inPercentOfMinutes(95).definition
    definition.period shouldBe SloPeriod.EveryMinute
    definition.requiredPercent shouldBe 95
  }

  it should "build the browser scopes on all the browser samples by default" in {
    slo.browserSteps.errorRatio.lt(1).definition.scope shouldBe SloScope.BrowserSteps(BrowserFilter.All)
    slo.browserWebVitals.lcp.percentile(75).lt(2500).definition.scope shouldBe SloScope.BrowserWebVitals(BrowserFilter.All)
    slo.browserApiCalls.count.gt(0).definition.scope shouldBe SloScope.BrowserApiCalls(BrowserFilter.All)
  }

  it should "narrow a browser scope" in {
    slo.browserSteps.named("Pay").inGroup("Checkout", "Payment").duration.max.lt(5000).definition.scope shouldBe
      SloScope.BrowserSteps(BrowserFilter(name = Some("Pay"), page = None, endpoint = None, group = Some(List("Checkout", "Payment"))))
    slo.browserApiCalls.named("Pay").endpoint("POST /api/cart").inGroup("Checkout").errorRatio.lt(1).definition.scope shouldBe
      SloScope.BrowserApiCalls(BrowserFilter(name = Some("Pay"), page = None, endpoint = Some("POST /api/cart"), group = Some(List("Checkout"))))
  }

  it should "build the measures of the browser scopes" in {
    slo.browserSteps.duration.percentile(95).lt(3000).definition.measure shouldBe SloMeasure.Duration(SloStat.Percentile(95))
    slo.browserWebVitals.lcp.percentile(75).lt(2500).definition.measure shouldBe SloMeasure.Vital(WebVital.Lcp, SloStat.Percentile(75))
    slo.browserWebVitals.inp.max.lt(500).definition.measure shouldBe SloMeasure.Vital(WebVital.Inp, SloStat.Max)
    slo.browserWebVitals.cls.mean.lt(0.1).definition.measure shouldBe SloMeasure.Vital(WebVital.Cls, SloStat.Mean)
    slo.browserWebVitals.fcp.min.lt(1800).definition.measure shouldBe SloMeasure.Vital(WebVital.Fcp, SloStat.Min)
    slo.browserWebVitals.ttfb.stdDev.lt(100).definition.measure shouldBe SloMeasure.Vital(WebVital.Ttfb, SloStat.StandardDeviation)
    slo.browserApiCalls.responseTime.percentile(99).lt(800).definition.measure shouldBe SloMeasure.ResponseTime(SloStat.Percentile(99), SloStatus.All)
  }

  it should "build only browser SLOs that the model accepts, except CLS on each minute" in {
    val valid = List(
      slo.browserSteps.duration.mean.lt(3000).inEveryMinute,
      slo.browserSteps.throughput.gt(1),
      slo.browserWebVitals.cls.percentile(75).lt(0.1),
      slo.browserWebVitals.inp.percentile(75).lt(200).inPercentOfMinutes(90),
      slo.browserApiCalls.successRatio.gt(99).inEveryMinute
    )
    valid.foreach(s => model.Slo.validate(s.definition) shouldBe empty)
    model.Slo.validate(slo.browserWebVitals.cls.percentile(75).lt(0.1).inEveryMinute.definition) shouldBe List("CLS is only available on the whole run")
  }
}
