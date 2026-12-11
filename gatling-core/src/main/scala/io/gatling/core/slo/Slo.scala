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

/**
 * A service level objective, built from one of the scopes of [[io.gatling.core.Predef.slo slo]], for example `slo.requests.errorRatio.lt(1)`.
 *
 * By default, an SLO applies to the whole run and fails the run when it is not met.
 */
final class Slo private[gatling] (private[gatling] val definition: model.Slo) {

  /**
   * Checks the SLO on each minute of the run, not on the whole run. Each minute with samples must meet the condition. Gatling Enterprise only.
   */
  def inEveryMinute: Slo = inPercentOfMinutes(100)

  /**
   * Checks the SLO on each minute of the run, not on the whole run. This percentage of the minutes with samples must meet the condition. Gatling Enterprise
   * only.
   *
   * @param percent
   *   the percentage of the minutes, in ]0, 100]
   */
  def inPercentOfMinutes(percent: Double): Slo =
    new Slo(definition.copy(period = model.SloPeriod.EveryMinute, requiredPercent = percent))

  override def toString: String = definition.toString
}

object Slo {

  private def path(head: String, tail: Seq[String]): List[String] = head :: tail.toList

  /** The scopes an SLO starts from, as `slo` in the DSL. */
  object Scopes {

    /** All the requests of the run, as one. */
    def requests: RequestScope = new RequestScope(model.SloScope.Requests)

    /** Each request of the run, one by one. */
    def forEachRequest: RequestScope = new RequestScope(model.SloScope.ForEachRequest)

    /** One request, by its groups then its name: `slo.request("Checkout", "Login")`. */
    def request(path: String, pathParts: String*): RequestScope = {
      val parts = Slo.path(path, pathParts)
      new RequestScope(model.SloScope.Request(parts.init, parts.last))
    }

    /** One group, by its path from the root group: `slo.group("Checkout", "Payment")`. */
    def group(path: String, pathParts: String*): GroupScope = new GroupScope(model.SloScope.Group(Slo.path(path, pathParts)))

    /** Each group of the run, one by one. */
    def forEachGroup: GroupScope = new GroupScope(model.SloScope.ForEachGroup)

    /** The steps of the browser users, as one. Narrow it with `named` and `inGroup`. Gatling Enterprise only. */
    def browserSteps: BrowserStepScope = new BrowserStepScope(model.BrowserFilter.All)

    /** The Web Vitals of the pages that the browser users load, as one. Narrow it with `named` and `inGroup`. Gatling Enterprise only. */
    def browserWebVitals: BrowserWebVitalScope = new BrowserWebVitalScope(model.BrowserFilter.All)

    /** The API calls of the pages that the browser users load, as one. Narrow it with `named`, `endpoint` and `inGroup`. Gatling Enterprise only. */
    def browserApiCalls: BrowserApiCallScope = new BrowserApiCallScope(model.BrowserFilter.All)
  }

  final class RequestScope private[slo] (scope: model.SloScope) {
    def responseTime: StatStep = new StatStep(scope, model.SloMeasure.ResponseTime(_, model.SloStatus.All))
    def count: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.All))
    def successCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ok))
    def errorCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ko))
    def successRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ok))
    def errorRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ko))
    def throughput: ConditionStep = new ConditionStep(scope, model.SloMeasure.MeanPerSecond)
  }

  final class GroupScope private[slo] (scope: model.SloScope) {

    /** From the start to the end of the group, pauses included. Gatling Enterprise only. */
    def duration: StatStep = new StatStep(scope, model.SloMeasure.Duration(_))

    /** The time spent in the requests of the group, pauses excluded. */
    def activeTime: StatStep = new StatStep(scope, model.SloMeasure.ActiveTime(_))
    def count: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.All))
    def successCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ok))
    def errorCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ko))
    def successRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ok))
    def errorRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ko))
    def throughput: ConditionStep = new ConditionStep(scope, model.SloMeasure.MeanPerSecond)
  }

  final class BrowserStepScope private[slo] (filter: model.BrowserFilter) {
    private def scope: model.SloScope = model.SloScope.BrowserSteps(filter)

    /** Only the steps with this name. */
    def named(name: String): BrowserStepScope = new BrowserStepScope(filter.copy(name = Some(name)))

    /** Only the steps in this group, by its path from the root group: `inGroup("Checkout", "Payment")`. */
    def inGroup(path: String, pathParts: String*): BrowserStepScope = new BrowserStepScope(filter.copy(group = Some(Slo.path(path, pathParts))))

    /** From the start to the end of the step. */
    def duration: StatStep = new StatStep(scope, model.SloMeasure.Duration(_))
    def count: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.All))
    def successCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ok))
    def errorCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ko))
    def successRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ok))
    def errorRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ko))
    def throughput: ConditionStep = new ConditionStep(scope, model.SloMeasure.MeanPerSecond)
  }

  final class BrowserWebVitalScope private[slo] (filter: model.BrowserFilter) {
    private def scope: model.SloScope = model.SloScope.BrowserWebVitals(filter)

    /** Only the pages that the steps with this name load. */
    def named(name: String): BrowserWebVitalScope = new BrowserWebVitalScope(filter.copy(name = Some(name)))

    /** Only the pages that the steps in this group load, by its path from the root group: `inGroup("Checkout", "Payment")`. */
    def inGroup(path: String, pathParts: String*): BrowserWebVitalScope = new BrowserWebVitalScope(filter.copy(group = Some(Slo.path(path, pathParts))))

    /** Largest Contentful Paint, in milliseconds. */
    def lcp: StatStep = new StatStep(scope, model.SloMeasure.Vital(model.WebVital.Lcp, _))

    /** Interaction to Next Paint, in milliseconds. */
    def inp: StatStep = new StatStep(scope, model.SloMeasure.Vital(model.WebVital.Inp, _))

    /** Cumulative Layout Shift, without unit. On the whole run only. */
    def cls: StatStep = new StatStep(scope, model.SloMeasure.Vital(model.WebVital.Cls, _))

    /** First Contentful Paint, in milliseconds. */
    def fcp: StatStep = new StatStep(scope, model.SloMeasure.Vital(model.WebVital.Fcp, _))

    /** Time To First Byte, in milliseconds. */
    def ttfb: StatStep = new StatStep(scope, model.SloMeasure.Vital(model.WebVital.Ttfb, _))
  }

  final class BrowserApiCallScope private[slo] (filter: model.BrowserFilter) {
    private def scope: model.SloScope = model.SloScope.BrowserApiCalls(filter)

    /** Only the API calls of the steps with this name. */
    def named(name: String): BrowserApiCallScope = new BrowserApiCallScope(filter.copy(name = Some(name)))

    /** Only the API calls to this endpoint, for example `POST /api/cart`. */
    def endpoint(endpoint: String): BrowserApiCallScope = new BrowserApiCallScope(filter.copy(endpoint = Some(endpoint)))

    /** Only the API calls of the steps in this group, by its path from the root group: `inGroup("Checkout", "Payment")`. */
    def inGroup(path: String, pathParts: String*): BrowserApiCallScope = new BrowserApiCallScope(filter.copy(group = Some(Slo.path(path, pathParts))))

    def responseTime: StatStep = new StatStep(scope, model.SloMeasure.ResponseTime(_, model.SloStatus.All))
    def count: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.All))
    def successCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ok))
    def errorCount: ConditionStep = new ConditionStep(scope, model.SloMeasure.Count(model.SloStatus.Ko))
    def successRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ok))
    def errorRatio: ConditionStep = new ConditionStep(scope, model.SloMeasure.Percent(model.SloStatus.Ko))
    def throughput: ConditionStep = new ConditionStep(scope, model.SloMeasure.MeanPerSecond)
  }

  final class StatStep private[slo] (scope: model.SloScope, measure: model.SloStat => model.SloMeasure) {
    private def next(stat: model.SloStat): ConditionStep = new ConditionStep(scope, measure(stat))

    def min: ConditionStep = next(model.SloStat.Min)
    def max: ConditionStep = next(model.SloStat.Max)
    def mean: ConditionStep = next(model.SloStat.Mean)
    def stdDev: ConditionStep = next(model.SloStat.StandardDeviation)
    def percentile(value: Double): ConditionStep = next(model.SloStat.Percentile(value))
  }

  final class ConditionStep private[slo] (scope: model.SloScope, measure: model.SloMeasure) {
    private def next(condition: model.SloCondition): Slo = new Slo(model.Slo.wholeRun(scope, measure, condition))

    def lt(threshold: Double): Slo = next(model.SloCondition.Lt(threshold))
    def lte(threshold: Double): Slo = next(model.SloCondition.Lte(threshold))
    def gt(threshold: Double): Slo = next(model.SloCondition.Gt(threshold))
    def gte(threshold: Double): Slo = next(model.SloCondition.Gte(threshold))
    def is(value: Double): Slo = next(model.SloCondition.Is(value))
    def between(min: Double, max: Double): Slo = between(min, max, inclusive = true)
    def between(min: Double, max: Double, inclusive: Boolean): Slo = next(model.SloCondition.Between(min, max, inclusive))
    def in(values: Double*): Slo = next(model.SloCondition.In(values.toList))
  }
}
