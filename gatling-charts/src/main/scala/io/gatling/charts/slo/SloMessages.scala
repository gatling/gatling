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

import java.util.Locale

import io.gatling.shared.model.slo._

/** Renders SLOs and their results for humans, in the console and in the HTML report. */
private[gatling] object SloMessages {

  /** The number of failing paths of a `forEach` scope that the console lists. */
  val MaxListedPaths: Int = 10

  sealed trait Outcome extends Product with Serializable {
    def label: String
  }

  object Outcome {
    case object Met extends Outcome { override val label: String = "OK" }
    case object Breached extends Outcome { override val label: String = "KO" }
    case object Warning extends Outcome { override val label: String = "WARN" }
    case object NotEvaluated extends Outcome { override val label: String = "N/A" }
  }

  def outcome(result: SloResult): Outcome =
    result match {
      case SloResult.NotEvaluated(_)                         => Outcome.NotEvaluated
      case evaluated: SloResult.Evaluated if evaluated.isMet => Outcome.Met
      case _ if result.slo.severity == SloSeverity.Warn      => Outcome.Warning
      case _                                                 => Outcome.Breached
    }

  /** Whether the result fails the run: a breached SLO, or a scope that the run doesn't have, unless the SLO only warns. */
  def failsRun(result: SloResult): Boolean = outcome(result) == Outcome.Breached

  private def number(value: Double): String =
    if (value == math.rint(value) && !value.isInfinite) value.toLong.toString else String.format(Locale.ROOT, "%.2f", value)

  private def path(parts: List[String]): String = parts.mkString(" / ")

  def path(sloPath: SloPath): String =
    sloPath match {
      case SloPath.AllRequests           => "all requests"
      case SloPath.Request(groups, name) => path(groups ::: name :: Nil)
      case SloPath.Group(groups)         => path(groups)
    }

  private def filter(filter: BrowserFilter): String =
    List(
      filter.name.map(name => s"named $name"),
      filter.page.map(page => s"on $page"),
      filter.endpoint.map(endpoint => s"to $endpoint"),
      filter.group.map(group => s"in group ${path(group)}")
    ).flatten match {
      case Nil   => ""
      case parts => parts.mkString(" ", " ", "")
    }

  private def scope(scope: SloScope): String =
    scope match {
      case SloScope.Requests              => "all requests"
      case SloScope.ForEachRequest        => "each request"
      case SloScope.Request(groups, name) => s"request ${path(groups ::: name :: Nil)}"
      case SloScope.Group(groups)         => s"group ${path(groups)}"
      case SloScope.ForEachGroup          => "each group"
      case SloScope.RequestOrGroup(parts) => path(parts)
      case SloScope.BrowserSteps(f)       => s"browser steps${filter(f)}"
      case SloScope.BrowserWebVitals(f)   => s"browser Web Vitals${filter(f)}"
      case SloScope.BrowserApiCalls(f)    => s"browser API calls${filter(f)}"
    }

  private def stat(stat: SloStat): String =
    stat match {
      case SloStat.Min               => "min"
      case SloStat.Max               => "max"
      case SloStat.Mean              => "mean"
      case SloStat.StandardDeviation => "standard deviation of"
      case SloStat.Percentile(value) => s"p${number(value)}"
    }

  private def vital(vital: WebVital): String =
    vital match {
      case WebVital.Lcp  => "LCP"
      case WebVital.Inp  => "INP"
      case WebVital.Cls  => "CLS"
      case WebVital.Fcp  => "FCP"
      case WebVital.Ttfb => "TTFB"
    }

  private def status(status: SloStatus): String =
    status match {
      case SloStatus.All => ""
      case SloStatus.Ok  => "successful "
      case SloStatus.Ko  => "failed "
    }

  private def measure(measure: SloMeasure): String =
    measure match {
      case SloMeasure.ResponseTime(s, st)    => s"${stat(s)} ${status(st)}response time"
      case SloMeasure.Duration(s)            => s"${stat(s)} duration"
      case SloMeasure.ActiveTime(s)          => s"${stat(s)} active time"
      case SloMeasure.Vital(v, s)            => s"${stat(s)} ${vital(v)}"
      case SloMeasure.Count(st)              => s"${status(st)}count"
      case SloMeasure.Percent(SloStatus.Ko)  => "error ratio"
      case SloMeasure.Percent(SloStatus.Ok)  => "success ratio"
      case SloMeasure.Percent(SloStatus.All) => "percentage of all"
      case SloMeasure.MeanPerSecond          => "throughput"
    }

  private def unit(measure: SloMeasure): String =
    measure match {
      case SloMeasure.ResponseTime(_, _) | SloMeasure.Duration(_) | SloMeasure.ActiveTime(_) => " ms"
      case SloMeasure.Vital(WebVital.Cls, _)                                                 => ""
      case SloMeasure.Vital(_, _)                                                            => " ms"
      case SloMeasure.Percent(_)                                                             => " %"
      case SloMeasure.MeanPerSecond                                                          => "/s"
      case SloMeasure.Count(_)                                                               => ""
    }

  private def condition(condition: SloCondition, unit: String): String =
    condition match {
      case SloCondition.Lt(value)                    => s"< ${number(value)}$unit"
      case SloCondition.Lte(value)                   => s"<= ${number(value)}$unit"
      case SloCondition.Gt(value)                    => s"> ${number(value)}$unit"
      case SloCondition.Gte(value)                   => s">= ${number(value)}$unit"
      case SloCondition.Is(value)                    => s"= ${number(value)}$unit"
      case SloCondition.Between(lower, upper, true)  => s"between ${number(lower)} and ${number(upper)}$unit"
      case SloCondition.Between(lower, upper, false) => s"strictly between ${number(lower)} and ${number(upper)}$unit"
      case SloCondition.In(elements)                 => s"in ${elements.map(number).mkString("{", ", ", "}")}$unit"
    }

  private def period(slo: Slo): String =
    slo.period match {
      case SloPeriod.WholeRun                                  => ""
      case SloPeriod.EveryMinute if slo.requiredPercent == 100 => " in every minute"
      case SloPeriod.EveryMinute                               => s" in ${number(slo.requiredPercent)} % of the minutes"
      case SloPeriod.EverySecond if slo.requiredPercent == 100 => " in every second"
      case SloPeriod.EverySecond                               => s" in ${number(slo.requiredPercent)} % of the seconds"
    }

  /** The SLO in a few words, for example `all requests: error ratio < 1 %`. */
  def describe(slo: Slo): String =
    s"${scope(slo.scope)}: ${measure(slo.measure)} ${condition(slo.condition, unit(slo.measure))}${period(slo)}"

  /** The actual value of a single scope, or the number of failing paths of a `forEach` scope. */
  def detail(result: SloResult): String =
    result match {
      case SloResult.NotEvaluated(_)                                       => "evaluated by Gatling Enterprise only"
      case SloResult.Unresolved(_, error)                                  => error
      case SloResult.Evaluated(slo, List(single)) if !isForEach(slo.scope) =>
        s"actual ${number(single.actualValue)}${unit(slo.measure)}"
      case SloResult.Evaluated(_, paths) =>
        val failing = paths.count(!_.isMet)
        if (failing == 0) s"${paths.size} paths, all met" else s"$failing of ${paths.size} paths not met"
    }

  private def isForEach(scope: SloScope): Boolean =
    scope match {
      case SloScope.ForEachRequest | SloScope.ForEachGroup => true
      case _                                               => false
    }

  /** The console lines of a result: one line, then the failing paths of a `forEach` scope, up to [[MaxListedPaths]]. */
  def consoleLines(result: SloResult): List[String] = {
    val head = s"[${outcome(result).label}] ${describe(result.slo)} (${detail(result)})"
    val failingPaths = result match {
      case SloResult.Evaluated(slo, paths) if isForEach(slo.scope) =>
        val failing = paths.filterNot(_.isMet)
        val listed = failing.take(MaxListedPaths).map(p => s"  - ${path(p.path)}: actual ${number(p.actualValue)}${unit(slo.measure)}")
        if (failing.sizeIs > MaxListedPaths) listed ::: List(s"  - ... and ${failing.size - MaxListedPaths} more") else listed
      case _ => Nil
    }
    head :: failingPaths
  }
}
