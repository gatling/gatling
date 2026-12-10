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

import io.gatling.commons.stats.assertion.Assertion
import io.gatling.shared.model.slo._

/** Writes SLOs as the DSL code that builds them, so that users can replace their assertions. */
private[gatling] object SloCode {

  sealed trait Syntax extends Product with Serializable

  object Syntax {
    case object Scala extends Syntax
    case object Java extends Syntax
    case object Kotlin extends Syntax
  }

  /**
   * The `slos(...)` call that replaces these assertions, with the same results.
   *
   * @param resolve
   *   finds the request or the group of an assertion path in the run
   */
  def assertionsReplacement(assertions: List[Assertion], syntax: Syntax, resolve: List[String] => Option[SloPath]): String = {
    val entries = assertions.map(AssertionToSlo.toSlo).map { slo =>
      slo.scope match {
        case SloScope.RequestOrGroup(parts) =>
          resolve(parts) match {
            case Some(SloPath.Request(groups, name)) => render(slo.copy(scope = SloScope.Request(groups, name)), syntax)
            case Some(SloPath.Group(groups))         => render(asGroupSlo(slo, groups), syntax)
            case _                                   =>
              val alternatives = List(
                render(slo.copy(scope = SloScope.Request(parts.init, parts.last)), syntax).map(code => s"$code for a request"),
                render(asGroupSlo(slo, parts), syntax).map(code => s"$code for a group")
              ).collect { case Right(code) => code }
              Left(s"${parts.mkString("\"", " / ", "\"")} is not in this run, use ${alternatives.mkString(", or ")}")
          }
        case _ => render(slo, syntax)
      }
    }

    slosCall(entries)
  }

  // On a group, an assertion reads the active time of the group.
  private def asGroupSlo(slo: Slo, groups: List[String]): Slo =
    slo.copy(
      scope = SloScope.Group(groups),
      measure = slo.measure match {
        case SloMeasure.ResponseTime(stat, SloStatus.All) => SloMeasure.ActiveTime(stat)
        case other                                        => other
      }
    )

  /** The `slos(...)` call. A `Left` entry is a comment, for an SLO that has no code. */
  private def slosCall(entries: List[Either[String, String]]): String = {
    val lastCodeIndex = entries.lastIndexWhere(_.isRight)
    val lines = entries.zipWithIndex.map {
      case (Right(code), index) => if (index == lastCodeIndex) s"  $code" else s"  $code,"
      case (Left(comment), _)   => s"  // $comment"
    }
    ("slos(" :: lines ::: List(")")).mkString(System.lineSeparator)
  }

  /** The DSL code of this SLO, or why the DSL can't build it. */
  def render(slo: Slo, syntax: Syntax): Either[String, String] = {
    val writer = new Writer(syntax)
    for {
      scope <- writer.scope(slo.scope)
      measure <- writer.measure(slo.measure)
      _ <- writer.checkSeverity(slo.severity)
      period <- writer.period(slo)
    } yield scope + measure + writer.condition(slo.condition) + period
  }

  private final class Writer(syntax: Syntax) {

    // Scala calls a method without parameters without parentheses.
    private def call(name: String): String =
      syntax match {
        case Syntax.Scala => s".$name"
        case _            => s".$name()"
      }

    private def call(name: String, arguments: String*): String = s".$name(${arguments.mkString(", ")})"

    private def string(value: String): String = {
      val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
      // Kotlin interpolates "$name" in a string literal.
      val literal = syntax match {
        case Syntax.Kotlin => escaped.replace("$", "\\$")
        case _             => escaped
      }
      s"\"$literal\""
    }

    // Kotlin does not convert an integer literal to a Double parameter.
    private def number(value: Double): String =
      if (value.isWhole && math.abs(value) < 1e15) {
        syntax match {
          case Syntax.Kotlin => s"${value.toLong}.0"
          case _             => value.toLong.toString
        }
      } else {
        value.toString
      }

    private def path(parts: List[String]): String = parts.map(string).mkString(", ")

    // The DSL has no page filter: the browser stats do not keep the page.
    private def filter(filter: BrowserFilter): Either[String, String] =
      if (filter.page.isDefined) {
        Left("the DSL has no page filter on the browser scopes")
      } else {
        Right(
          filter.name.map(name => call("named", string(name))).getOrElse("") +
            filter.endpoint.map(endpoint => call("endpoint", string(endpoint))).getOrElse("") +
            filter.group.map(groups => call("inGroup", path(groups))).getOrElse("")
        )
      }

    def scope(scope: SloScope): Either[String, String] =
      scope match {
        case SloScope.Requests              => Right("Slo" + call("requests"))
        case SloScope.ForEachRequest        => Right("Slo" + call("forEachRequest"))
        case SloScope.Request(groups, name) => Right("Slo" + call("request", path(groups ::: List(name))))
        case SloScope.Group(groups)         => Right("Slo" + call("group", path(groups)))
        case SloScope.ForEachGroup          => Right("Slo" + call("forEachGroup"))
        case SloScope.RequestOrGroup(parts) => Left(s"the DSL has no scope for a request or a group ${parts.mkString(" / ")}")
        case SloScope.BrowserSteps(f)       => filter(f).map("Slo" + call("browserSteps") + _)
        case SloScope.BrowserWebVitals(f)   => filter(f).map("Slo" + call("browserWebVitals") + _)
        case SloScope.BrowserApiCalls(f)    => filter(f).map("Slo" + call("browserApiCalls") + _)
      }

    private def stat(stat: SloStat): String =
      stat match {
        case SloStat.Min               => call("min")
        case SloStat.Max               => call("max")
        case SloStat.Mean              => call("mean")
        case SloStat.StandardDeviation => call("stdDev")
        case SloStat.Percentile(value) => call("percentile", number(value))
      }

    private def vital(vital: WebVital): String =
      vital match {
        case WebVital.Lcp  => call("lcp")
        case WebVital.Inp  => call("inp")
        case WebVital.Cls  => call("cls")
        case WebVital.Fcp  => call("fcp")
        case WebVital.Ttfb => call("ttfb")
      }

    def measure(measure: SloMeasure): Either[String, String] =
      measure match {
        case SloMeasure.ResponseTime(s, SloStatus.All) => Right(call("responseTime") + stat(s))
        case SloMeasure.ResponseTime(_, status)        => Left(s"the DSL has no response time of the $status responses only")
        case SloMeasure.Count(SloStatus.All)           => Right(call("count"))
        case SloMeasure.Count(SloStatus.Ok)            => Right(call("successCount"))
        case SloMeasure.Count(SloStatus.Ko)            => Right(call("errorCount"))
        case SloMeasure.Percent(SloStatus.Ok)          => Right(call("successRatio"))
        case SloMeasure.Percent(SloStatus.Ko)          => Right(call("errorRatio"))
        case SloMeasure.Percent(SloStatus.All)         => Left("the percentage of all the requests is always 100, remove this assertion")
        case SloMeasure.MeanPerSecond                  => Right(call("throughput"))
        case SloMeasure.Duration(s)                    => Right(call("duration") + stat(s))
        case SloMeasure.ActiveTime(s)                  => Right(call("activeTime") + stat(s))
        case SloMeasure.Vital(v, s)                    => Right(vital(v) + stat(s))
      }

    def condition(condition: SloCondition): String =
      condition match {
        case SloCondition.Lt(value)  => call("lt", number(value))
        case SloCondition.Lte(value) => call("lte", number(value))
        case SloCondition.Gt(value)  => call("gt", number(value))
        case SloCondition.Gte(value) => call("gte", number(value))
        case SloCondition.Is(value)  =>
          // "is" and "in" are keywords in Kotlin: the Java DSL has aliases.
          syntax match {
            case Syntax.Kotlin => call("shouldBe", number(value))
            case _             => call("is", number(value))
          }
        case SloCondition.Between(lower, upper, true)  => call("between", number(lower), number(upper))
        case SloCondition.Between(lower, upper, false) =>
          syntax match {
            case Syntax.Scala => call("between", number(lower), number(upper), "inclusive = false")
            case _            => call("between", number(lower), number(upper), "false")
          }
        case SloCondition.In(values) =>
          syntax match {
            case Syntax.Kotlin => call("within", values.map(number): _*)
            case _             => call("in", values.map(number): _*)
          }
      }

    def period(slo: Slo): Either[String, String] =
      slo.period match {
        case SloPeriod.WholeRun                                  => Right("")
        case SloPeriod.EveryMinute if slo.requiredPercent == 100 => Right(call("inEveryMinute"))
        case SloPeriod.EveryMinute                               => Right(call("inPercentOfMinutes", number(slo.requiredPercent)))
        // Only Gatling Enterprise checks an SLO on each second, for the UI SLOs of a test with the previous SLO behavior.
        case SloPeriod.EverySecond => Left("the DSL has no SLO on each second")
      }

    // An SLO written in code fails the run when it is not met. Only Gatling Enterprise sets the severity warn, on the SLOs of a test.
    def checkSeverity(severity: SloSeverity): Either[String, Unit] =
      severity match {
        case SloSeverity.Fail => Right(())
        case SloSeverity.Warn => Left("the DSL has no SLO that only warns")
      }
  }
}
