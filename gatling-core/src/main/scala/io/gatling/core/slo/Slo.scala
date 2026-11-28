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

import scala.concurrent.duration.FiniteDuration

import io.gatling.shared.model.{ slo => model }

/**
 * A service level objective, built from one of the scopes of the [[Slo$ Slo]] object, for example `Slo.requests.errorRatio.lt(1)`.
 *
 * By default, an SLO applies to the whole run and fails the run when it is not met.
 */
final class Slo private[gatling] (private[gatling] val definition: model.Slo) {

  /** Checks the SLO in windows of this duration, in whole seconds, instead of on the whole run. */
  def per(window: FiniteDuration): Slo = {
    require(window.toMillis % 1000 == 0, s"SLO window must be a whole number of seconds, got $window")
    new Slo(definition.copy(window = model.SloWindow.Fixed(window.toSeconds.toInt)))
  }

  /** The percentage of the windows that must meet the condition, 100 by default. Only for an SLO with a window. */
  def compliance(percent: Double): Slo = new Slo(definition.copy(compliance = percent))

  /** Reports the SLO without failing the run when it is not met. */
  def warnOnBreach: Slo = new Slo(definition.copy(severity = model.SloSeverity.Warn))

  /** Stops the run as soon as the SLO is not met, and fails it. Gatling Enterprise only. */
  def stopRunOnBreach: Slo = new Slo(definition.copy(severity = model.SloSeverity.StopRun))

  override def toString: String = definition.toString
}

object Slo {

  private def path(head: String, tail: Seq[String]): List[String] = head :: tail.toList

  /** All the requests of the run, as one. */
  def requests: RequestScope = new RequestScope(model.SloScope.Requests)

  /** Each request of the run, one by one. */
  def forEachRequest: RequestScope = new RequestScope(model.SloScope.ForEachRequest)

  /** One request, by its groups then its name: `Slo.request("Checkout", "Login")`. */
  def request(path: String, pathParts: String*): RequestScope = {
    val parts = Slo.path(path, pathParts)
    new RequestScope(model.SloScope.Request(parts.init, parts.last))
  }

  /** One group, by its path from the root group: `Slo.group("Checkout", "Payment")`. */
  def group(path: String, pathParts: String*): GroupScope = new GroupScope(model.SloScope.Group(Slo.path(path, pathParts)))

  /** Each group of the run, one by one. */
  def forEachGroup: GroupScope = new GroupScope(model.SloScope.ForEachGroup)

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
