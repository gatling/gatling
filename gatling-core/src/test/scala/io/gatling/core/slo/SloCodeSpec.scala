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

import io.gatling.commons.stats.assertion._
import io.gatling.core.slo.SloCode.Syntax
import io.gatling.shared.model.{ slo => model }
import io.gatling.shared.model.slo.SloPath

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SloCodeSpec extends AnyFlatSpecLike with Matchers {

  // Each expected code is the code of the SLO next to it.
  private val scalaCases: List[(Slo, String)] = List(
    Slo.requests.errorRatio.lt(1) -> """Slo.requests.errorRatio.lt(1)""",
    Slo.forEachRequest.responseTime.percentile(99.9).lte(500) -> """Slo.forEachRequest.responseTime.percentile(99.9).lte(500)""",
    Slo.request("Checkout", "Login").count.gt(10) -> """Slo.request("Checkout", "Login").count.gt(10)""",
    Slo.request("Home").successCount.gte(10) -> """Slo.request("Home").successCount.gte(10)""",
    Slo.group("Checkout").activeTime.max.is(2500) -> """Slo.group("Checkout").activeTime.max.is(2500)""",
    Slo.forEachGroup.successRatio.between(90, 100) -> """Slo.forEachGroup.successRatio.between(90, 100)""",
    Slo.group("Checkout").duration.stdDev.between(1, 5, inclusive = false) -> """Slo.group("Checkout").duration.stdDev.between(1, 5, inclusive = false)""",
    Slo.requests.errorCount.in(0, 1) -> """Slo.requests.errorCount.in(0, 1)""",
    Slo.requests.throughput.gt(0.5) -> """Slo.requests.throughput.gt(0.5)""",
    Slo.group("Checkout").duration.mean.lt(3000) -> """Slo.group("Checkout").duration.mean.lt(3000)""",
    Slo.requests.responseTime.percentile(75).lt(2500).inEveryMinute -> """Slo.requests.responseTime.percentile(75).lt(2500).inEveryMinute""",
    Slo.requests.responseTime.percentile(75).lt(2500).inPercentOfMinutes(90) ->
      """Slo.requests.responseTime.percentile(75).lt(2500).inPercentOfMinutes(90)""",
    Slo.browserSteps.named("Pay").inGroup("Checkout", "Payment").duration.mean.lt(3000) ->
      """Slo.browserSteps.named("Pay").inGroup("Checkout", "Payment").duration.mean.lt(3000)""",
    Slo.browserWebVitals.lcp.percentile(75).lt(2500).inPercentOfMinutes(90) ->
      """Slo.browserWebVitals.lcp.percentile(75).lt(2500).inPercentOfMinutes(90)""",
    Slo.browserWebVitals.named("Open cart").cls.max.lt(0.1) -> """Slo.browserWebVitals.named("Open cart").cls.max.lt(0.1)""",
    Slo.browserApiCalls.named("Pay").endpoint("POST /api/cart").responseTime.min.gt(1) ->
      """Slo.browserApiCalls.named("Pay").endpoint("POST /api/cart").responseTime.min.gt(1)"""
  )

  "SloCode" should "not write an SLO that only warns, which the DSL cannot build" in {
    SloCode.render(Slo.requests.throughput.gt(0.5).definition.copy(severity = model.SloSeverity.Warn), Syntax.Scala) shouldBe
      Left("the DSL has no SLO that only warns")
  }

  it should "write the Scala code that builds an SLO" in {
    scalaCases.foreach { case (slo, code) =>
      SloCode.render(slo.definition, Syntax.Scala) shouldBe Right(code)
    }
  }

  it should "write the Java code that builds an SLO" in {
    SloCode.render(Slo.request("Checkout", "Login").responseTime.percentile(95).lt(500).definition, Syntax.Java) shouldBe
      Right("""Slo.request("Checkout", "Login").responseTime().percentile(95).lt(500)""")
    SloCode.render(Slo.group("Checkout").errorRatio.between(1, 5, inclusive = false).definition, Syntax.Java) shouldBe
      Right("""Slo.group("Checkout").errorRatio().between(1, 5, false)""")
    SloCode.render(Slo.requests.responseTime.max.is(2500).inEveryMinute.definition, Syntax.Java) shouldBe
      Right("""Slo.requests().responseTime().max().is(2500).inEveryMinute()""")
    SloCode.render(Slo.requests.errorRatio.lt(1).inPercentOfMinutes(99.5).definition, Syntax.Java) shouldBe
      Right("""Slo.requests().errorRatio().lt(1).inPercentOfMinutes(99.5)""")
    SloCode.render(Slo.browserWebVitals.inp.max.is(200).inEveryMinute.definition, Syntax.Java) shouldBe
      Right("""Slo.browserWebVitals().inp().max().is(200).inEveryMinute()""")
    SloCode.render(Slo.browserApiCalls.endpoint("GET /api/cart").inGroup("Checkout").errorCount.lt(1).definition, Syntax.Java) shouldBe
      Right("""Slo.browserApiCalls().endpoint("GET /api/cart").inGroup("Checkout").errorCount().lt(1)""")
  }

  it should "write the Kotlin code that builds an SLO, with Double literals and no keyword" in {
    SloCode.render(Slo.requests.errorCount.is(0).definition, Syntax.Kotlin) shouldBe Right("""Slo.requests().errorCount().shouldBe(0.0)""")
    SloCode.render(Slo.request("$price").count.in(1, 2.5).definition, Syntax.Kotlin) shouldBe
      Right("""Slo.request("\$price").count().within(1.0, 2.5)""")
    SloCode.render(Slo.requests.errorCount.is(0).inPercentOfMinutes(95).definition, Syntax.Kotlin) shouldBe
      Right("""Slo.requests().errorCount().shouldBe(0.0).inPercentOfMinutes(95.0)""")
  }

  it should "escape the strings" in {
    SloCode.render(Slo.request("say \"hi\" \\o/").count.gt(0).definition, Syntax.Scala) shouldBe
      Right("""Slo.request("say \"hi\" \\o/").count.gt(0)""")
  }

  it should "not write the SLOs that the DSL can't build" in {
    SloCode.render(
      model.Slo.wholeRun(model.SloScope.Requests, model.SloMeasure.Percent(model.SloStatus.All), model.SloCondition.Lt(5)),
      Syntax.Scala
    ) shouldBe a[
      Left[_, _]
    ]
    SloCode.render(
      model.Slo.wholeRun(model.SloScope.RequestOrGroup(List("a")), model.SloMeasure.Count(model.SloStatus.All), model.SloCondition.Lt(5)),
      Syntax.Scala
    ) shouldBe a[
      Left[_, _]
    ]
    SloCode.render(Slo.requests.errorRatio.lt(1).definition.copy(period = model.SloPeriod.EverySecond), Syntax.Scala) shouldBe
      Left("the DSL has no SLO on each second")
    SloCode.render(
      model.Slo.wholeRun(
        model.SloScope.BrowserWebVitals(model.BrowserFilter.All.copy(page = Some("/cart"))),
        model.SloMeasure.Vital(model.WebVital.Lcp, model.SloStat.Percentile(75)),
        model.SloCondition.Lt(2500)
      ),
      Syntax.Scala
    ) shouldBe Left("the DSL has no page filter on the browser scopes")
  }

  it should "replace assertions with the SLOs that give the same results, with the paths of the run" in {
    val assertions = List(
      Assertion(AssertionPath.Global, Target.Percent(CountMetric.FailedRequests), Condition.Lt(1)),
      Assertion(AssertionPath.ForAll, Target.Time(TimeMetric.ResponseTime, Stat.Percentile(95)), Condition.Lt(800)),
      Assertion(AssertionPath.Details(List("Checkout", "Login")), Target.Time(TimeMetric.ResponseTime, Stat.Max), Condition.Lt(500)),
      Assertion(AssertionPath.Details(List("Checkout")), Target.Time(TimeMetric.ResponseTime, Stat.Max), Condition.Lt(3000)),
      Assertion(AssertionPath.Details(List("Missing")), Target.Count(CountMetric.AllRequests), Condition.Gt(0)),
      Assertion(AssertionPath.Global, Target.Percent(CountMetric.AllRequests), Condition.Is(100))
    )

    val resolve: List[String] => Option[SloPath] = {
      case List("Checkout", "Login") => Some(SloPath.Request(List("Checkout"), "Login"))
      case List("Checkout")          => Some(SloPath.Group(List("Checkout")))
      case _                         => None
    }

    SloCode.assertionsReplacement(assertions, Syntax.Scala, resolve) shouldBe
      List(
        "slos(",
        "  Slo.requests.errorRatio.lt(1),",
        "  Slo.forEachRequest.responseTime.percentile(95).lt(800),",
        """  Slo.request("Checkout", "Login").responseTime.max.lt(500),""",
        """  Slo.group("Checkout").activeTime.max.lt(3000)""",
        """  // "Missing" is not in this run, use Slo.request("Missing").count.gt(0) for a request, or Slo.group("Missing").count.gt(0) for a group""",
        "  // the percentage of all the requests is always 100, remove this assertion",
        ")"
      ).mkString(System.lineSeparator)
  }
}
