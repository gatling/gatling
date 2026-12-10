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

package io.gatling.charts.slo

import io.gatling.shared.model.slo._

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SloMessagesSpec extends AnyFlatSpecLike with Matchers {

  private val ErrorRatio = Slo.wholeRun(SloScope.Requests, SloMeasure.Percent(SloStatus.Ko), SloCondition.Lt(1))
  private val EachRequestP95 = Slo.wholeRun(SloScope.ForEachRequest, SloMeasure.ResponseTime(SloStat.Percentile(95), SloStatus.All), SloCondition.Lte(500))

  private def failing(index: Int): SloResult.PathResult = SloResult.PathResult(SloPath.Request(List("group"), s"request $index"), 600, isMet = false)

  "SloMessages" should "print a single scope with its actual value" in {
    SloMessages.consoleLines(SloResult.Evaluated(ErrorRatio, List(SloResult.PathResult(SloPath.AllRequests, 0.5, isMet = true)))) shouldBe
      List("[OK] all requests: error ratio < 1 % (actual 0.50 %)")
  }

  it should "list the failing paths of a forEach scope, up to a limit" in {
    val met = SloResult.PathResult(SloPath.Request(Nil, "home"), 100, isMet = true)
    val lines = SloMessages.consoleLines(SloResult.Evaluated(EachRequestP95, met :: (1 to 12).map(failing).toList))
    lines.head shouldBe "[KO] each request: p95 response time <= 500 ms (12 of 13 paths not met)"
    lines.tail.head shouldBe "  - group / request 1: actual 600 ms"
    lines.last shouldBe "  - ... and 2 more"
    lines should have size (1 + SloMessages.MaxListedPaths + 1)
  }

  it should "describe an Enterprise only SLO on each minute as not evaluated, without failing the run" in {
    val groupDuration = Slo(
      SloScope.Group(List("Checkout")),
      SloMeasure.Duration(SloStat.Percentile(75)),
      SloCondition.Lt(2500),
      SloPeriod.EveryMinute,
      90,
      SloSeverity.Fail
    )
    val result = SloResult.NotEvaluated(groupDuration)
    SloMessages.consoleLines(result) shouldBe
      List("[N/A] group Checkout: p75 duration < 2500 ms in 90 % of the minutes (evaluated by Gatling Enterprise only)")
    SloMessages.failsRun(result) shouldBe false
  }

  it should "describe the browser SLOs, which only Gatling Enterprise evaluates" in {
    val lcp = Slo(
      SloScope.BrowserWebVitals(BrowserFilter.All.copy(name = Some("Open cart"))),
      SloMeasure.Vital(WebVital.Lcp, SloStat.Percentile(75)),
      SloCondition.Lt(2500),
      SloPeriod.WholeRun,
      100,
      SloSeverity.Fail
    )
    SloMessages.consoleLines(SloResult.NotEvaluated(lcp)) shouldBe
      List("[N/A] browser Web Vitals named Open cart: p75 LCP < 2500 ms (evaluated by Gatling Enterprise only)")
    SloMessages.failsRun(SloResult.NotEvaluated(lcp)) shouldBe false

    val cls = Slo.wholeRun(SloScope.BrowserWebVitals(BrowserFilter.All), SloMeasure.Vital(WebVital.Cls, SloStat.Max), SloCondition.Lt(0.1))
    SloMessages.describe(cls) shouldBe "browser Web Vitals: max CLS < 0.10"

    val apiCalls = Slo.wholeRun(
      SloScope.BrowserApiCalls(BrowserFilter(name = None, page = None, endpoint = Some("POST /api/cart"), group = Some(List("Checkout", "Payment")))),
      SloMeasure.Percent(SloStatus.Ko),
      SloCondition.Lt(1)
    )
    SloMessages.describe(apiCalls) shouldBe "browser API calls to POST /api/cart in group Checkout / Payment: error ratio < 1 %"

    val steps = Slo.wholeRun(SloScope.BrowserSteps(BrowserFilter.All), SloMeasure.Duration(SloStat.Mean), SloCondition.Lt(3000))
    SloMessages.describe(steps) shouldBe "browser steps: mean duration < 3000 ms"
  }

  it should "describe the period of an SLO" in {
    SloMessages.describe(ErrorRatio.copy(period = SloPeriod.EveryMinute)) shouldBe "all requests: error ratio < 1 % in every minute"
    SloMessages.describe(ErrorRatio.copy(period = SloPeriod.EverySecond, requiredPercent = 99.5)) shouldBe
      "all requests: error ratio < 1 % in 99.50 % of the seconds"
  }

  it should "only warn for a breached SLO with the warn severity" in {
    val breached = SloResult.Evaluated(ErrorRatio, List(SloResult.PathResult(SloPath.AllRequests, 3, isMet = false)))
    SloMessages.failsRun(breached) shouldBe true
    val warning = SloResult.Evaluated(ErrorRatio.copy(severity = SloSeverity.Warn), breached.paths)
    SloMessages.outcome(warning) shouldBe SloMessages.Outcome.Warning
    SloMessages.failsRun(warning) shouldBe false
  }

  it should "fail the run on a scope that the run doesn't have" in {
    SloMessages.failsRun(SloResult.Unresolved(ErrorRatio, "not found")) shouldBe true
  }
}
