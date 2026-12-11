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
import io.gatling.core.Predef.slo
import io.gatling.core.slo.SloCode.Syntax
import io.gatling.shared.model.{ slo => model }
import io.gatling.shared.model.slo.SloPath

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SloCodeSpec extends AnyFlatSpecLike with Matchers {

  // Each expected code is the code of the SLO next to it.
  private val scalaCases: List[(Slo, String)] = List(
    slo.requests.errorRatio.lt(1) -> """slo.requests.errorRatio.lt(1)""",
    slo.forEachRequest.responseTime.percentile(99.9).lte(500) -> """slo.forEachRequest.responseTime.percentile(99.9).lte(500)""",
    slo.request("Checkout", "Login").count.gt(10) -> """slo.request("Checkout", "Login").count.gt(10)""",
    slo.request("Home").successCount.gte(10) -> """slo.request("Home").successCount.gte(10)""",
    slo.group("Checkout").activeTime.max.is(2500) -> """slo.group("Checkout").activeTime.max.is(2500)""",
    slo.forEachGroup.successRatio.between(90, 100) -> """slo.forEachGroup.successRatio.between(90, 100)""",
    slo.group("Checkout").duration.stdDev.between(1, 5, inclusive = false) -> """slo.group("Checkout").duration.stdDev.between(1, 5, inclusive = false)""",
    slo.requests.errorCount.in(0, 1) -> """slo.requests.errorCount.in(0, 1)""",
    slo.requests.throughput.gt(0.5) -> """slo.requests.throughput.gt(0.5)""",
    slo.group("Checkout").duration.mean.lt(3000) -> """slo.group("Checkout").duration.mean.lt(3000)""",
    slo.requests.responseTime.percentile(75).lt(2500).inEveryMinute -> """slo.requests.responseTime.percentile(75).lt(2500).inEveryMinute""",
    slo.requests.responseTime.percentile(75).lt(2500).inPercentOfMinutes(90) ->
      """slo.requests.responseTime.percentile(75).lt(2500).inPercentOfMinutes(90)"""
  )

  "SloCode" should "not write an SLO that only warns, which the DSL cannot build" in {
    SloCode.render(slo.requests.throughput.gt(0.5).definition.copy(severity = model.SloSeverity.Warn), Syntax.Scala) shouldBe
      Left("the DSL has no SLO that only warns")
  }

  it should "write the Scala code that builds an SLO" in {
    scalaCases.foreach { case (s, code) =>
      SloCode.render(s.definition, Syntax.Scala) shouldBe Right(code)
    }
  }

  it should "write the Java code that builds an SLO" in {
    SloCode.render(slo.request("Checkout", "Login").responseTime.percentile(95).lt(500).definition, Syntax.Java) shouldBe
      Right("""slo.request("Checkout", "Login").responseTime().percentile(95).lt(500)""")
    SloCode.render(slo.group("Checkout").errorRatio.between(1, 5, inclusive = false).definition, Syntax.Java) shouldBe
      Right("""slo.group("Checkout").errorRatio().between(1, 5, false)""")
    SloCode.render(slo.requests.responseTime.max.is(2500).inEveryMinute.definition, Syntax.Java) shouldBe
      Right("""slo.requests().responseTime().max().is(2500).inEveryMinute()""")
    SloCode.render(slo.requests.errorRatio.lt(1).inPercentOfMinutes(99.5).definition, Syntax.Java) shouldBe
      Right("""slo.requests().errorRatio().lt(1).inPercentOfMinutes(99.5)""")
  }

  it should "write the Kotlin code that builds an SLO, with Double literals and no keyword" in {
    SloCode.render(slo.requests.errorCount.is(0).definition, Syntax.Kotlin) shouldBe Right("""slo.requests().errorCount().shouldBe(0.0)""")
    SloCode.render(slo.request("$price").count.in(1, 2.5).definition, Syntax.Kotlin) shouldBe
      Right("""slo.request("\$price").count().within(1.0, 2.5)""")
    SloCode.render(slo.requests.errorCount.is(0).inPercentOfMinutes(95).definition, Syntax.Kotlin) shouldBe
      Right("""slo.requests().errorCount().shouldBe(0.0).inPercentOfMinutes(95.0)""")
  }

  it should "escape the strings" in {
    SloCode.render(slo.request("say \"hi\" \\o/").count.gt(0).definition, Syntax.Scala) shouldBe
      Right("""slo.request("say \"hi\" \\o/").count.gt(0)""")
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
    SloCode.render(slo.requests.errorRatio.lt(1).definition.copy(period = model.SloPeriod.EverySecond), Syntax.Scala) shouldBe
      Left("the DSL has no SLO on each second")
    SloCode.render(slo.browserWebVitals.lcp.percentile(75).lt(2500).definition, Syntax.Scala) shouldBe a[Left[_, _]]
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
        "  slo.requests.errorRatio.lt(1),",
        "  slo.forEachRequest.responseTime.percentile(95).lt(800),",
        """  slo.request("Checkout", "Login").responseTime.max.lt(500),""",
        """  slo.group("Checkout").activeTime.max.lt(3000)""",
        """  // "Missing" is not in this run, use slo.request("Missing").count.gt(0) for a request, or slo.group("Missing").count.gt(0) for a group""",
        "  // the percentage of all the requests is always 100, remove this assertion",
        ")"
      ).mkString(System.lineSeparator)
  }
}
