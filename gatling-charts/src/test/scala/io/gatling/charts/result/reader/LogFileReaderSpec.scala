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

package io.gatling.charts.result.reader

import java.{ lang => jl }
import java.io.{ BufferedOutputStream, DataOutputStream, File, FileOutputStream }
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files

import scala.util.Using

import io.gatling.charts.stats.{ GeneralStats, Group, GroupStatsPath, LogFileData, LogFileReader, RequestStatsPath }
import io.gatling.commons.stats.{ KO, OK, Status }
import io.gatling.commons.stats.assertion._
import io.gatling.commons.util.GatlingVersion
import io.gatling.core.config.ConfigKeys._
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.stats.writer.LogFileDataWriter
import io.gatling.shared.model.slo.{ AssertionToSlo, SloEvaluator, SloResult }

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

@SuppressWarnings(Array("org.wartremover.warts.SeqApply"))
class LogFileReaderSpec extends AnyFlatSpecLike with Matchers {
  private val runUuid = "known_stats"
  private val resultsDirectory = {
    // we need a log file whose version matches Gatling's
    // the sample contains a static value while Gatling's is computed by sbt based on git
    // so we need to replace it

    // deleteOnExit deletes in reverse registration order: register parents first so they're empty when deleted
    val tmpResultsDirectory = Files.createTempDirectory("gatling")
    tmpResultsDirectory.toFile.deleteOnExit()
    val runDirectory = tmpResultsDirectory.resolve(runUuid).toFile
    runDirectory.mkdir()
    runDirectory.deleteOnExit()
    val logFileWithMatchingLibraryVersion = new File(runDirectory, LogFileDataWriter.LogFileName)
    logFileWithMatchingLibraryVersion.deleteOnExit()

    Using.resource(new DataOutputStream(new BufferedOutputStream(new FileOutputStream(logFileWithMatchingLibraryVersion)))) { os =>
      val sampleBytes =
        Using.resource(Thread.currentThread().getContextClassLoader.getResourceAsStream(s"$runUuid/${LogFileDataWriter.LogFileName}"))(_.readAllBytes())
      // run record header
      os.write(sampleBytes, 0, jl.Byte.BYTES)
      val gatlingFullVersionBytes = GatlingVersion.ThisVersion.fullVersion.getBytes(UTF_8)
      // Gatling version length
      os.writeInt(gatlingFullVersionBytes.length)
      os.write(gatlingFullVersionBytes)
      // rest of the original file, after skipping the original Gatling version in the file
      val offset = jl.Byte.BYTES + jl.Integer.BYTES + "3.12.1".getBytes(UTF_8).length
      os.write(sampleBytes, offset, sampleBytes.length - offset)
    }

    tmpResultsDirectory
  }

  private def logFileData(props: (String, _ <: Any)*): LogFileData = {
    val configuration = GatlingConfiguration.loadForTest(props: _*)
    LogFileReader(runUuid, resultsDirectory, configuration).read()
  }

  "When reading a single log file with known statistics, FileDataReader" should "return expected minResponseTime for correct request data" in {
    logFileData().requestGeneralStats(None, None, None).map(_.min).getOrElse(throw new IllegalStateException) shouldBe 87
  }

  it should "return expected maxResponseTime for correct request data" in {
    logFileData().requestGeneralStats(None, None, None).map(_.max).getOrElse(throw new IllegalStateException) shouldBe 368
  }

  it should "return expected responseTimeStandardDeviation for correct request data" in {
    val computedValue = logFileData().requestGeneralStats(None, None, None).map(_.stdDev).getOrElse(throw new IllegalStateException)
    val expectedValue = 2138
    val error = (computedValue.toDouble - expectedValue) / expectedValue

    error shouldBe <=(0.06)
  }

  it should "return expected responseTimePercentile for the p0 and p70" in {
    val fileData = logFileData(
      charting.indicators.Percentile1 -> 0,
      charting.indicators.Percentile2 -> 70
    )
    fileData.requestGeneralStats(None, None, None).map(_.percentile(0.0)).getOrElse(throw new IllegalStateException) shouldBe 87
    fileData.requestGeneralStats(None, None, None).map(_.percentile(70.0)).getOrElse(throw new IllegalStateException) shouldBe 113
  }

  it should "return expected result for the p99 and p100" in {
    val fileData = logFileData(
      charting.indicators.Percentile1 -> 99,
      charting.indicators.Percentile2 -> 100
    )
    fileData.requestGeneralStats(None, None, None).map(_.percentile(99.0)).getOrElse(throw new IllegalStateException) shouldBe 368
    fileData.requestGeneralStats(None, None, None).map(_.percentile(100.0)).getOrElse(throw new IllegalStateException) shouldBe 368
  }

  it should "indicate that all the request have their response time in between 0 and 100000" in {
    val fileData = logFileData(
      charting.indicators.LowerBound -> 0,
      charting.indicators.HigherBound -> 100000
    )
    val ranges = fileData.numberOfRequestInResponseTimeRanges(None, None)
    ranges.lowCount shouldBe 0
    ranges.middleCount shouldBe 104
    ranges.highCount shouldBe 0
    ranges.koCount shouldBe 1
  }

  it should "indicate that 1 request had a response time below 2500ms" in {
    val fileData = logFileData(
      charting.indicators.LowerBound -> 2500,
      charting.indicators.HigherBound -> 5000
    )
    fileData.numberOfRequestInResponseTimeRanges(None, None).lowCount shouldBe 104
  }

  it should "indicate that 5 request had a response time in between 2500ms and 5000ms" in {
    val fileData = logFileData(
      charting.indicators.LowerBound -> 2500,
      charting.indicators.HigherBound -> 5000
    )
    fileData.numberOfRequestInResponseTimeRanges(None, None).middleCount shouldBe 0
  }

  it should "indicate that 2 request had a response time above 5000ms" in {
    val fileData = logFileData(
      charting.indicators.LowerBound -> 2500,
      charting.indicators.HigherBound -> 5000
    )
    fileData.numberOfRequestInResponseTimeRanges(None, None).highCount shouldBe 0
  }

  // The value of a target, read directly from the general stats of a request or a group, as the assertions of Gatling 3.16 and older computed it.
  private def expectedValue(target: Target, stats: Option[Status] => Option[GeneralStats]): Double =
    target match {
      case Target.Count(CountMetric.FailedRequests)       => stats(Some(KO)).map(_.count.toDouble).getOrElse(0.0)
      case Target.Percent(CountMetric.SuccessfulRequests) =>
        val all = stats(None).map(_.count).getOrElse(0L)
        if (all == 0) 0.0 else stats(Some(OK)).map(_.count).getOrElse(0L) * 100.0 / all
      case Target.Time(TimeMetric.ResponseTime, Stat.Percentile(value)) => stats(None).map(_.percentile(value).toDouble).getOrElse(0.0)
      case Target.MeanRequestsPerSecond                                 => stats(None).map(_.meanRequestsPerSec).getOrElse(0.0)
      case _                                                            => fail(s"Unexpected target $target")
    }

  it should "give the SLOs of assertions the values of the general stats" in {
    val fileData = logFileData()
    val requests = fileData.statsPaths.collect { case RequestStatsPath(request, group) => (group, request) }
    val groups = fileData.statsPaths.collect { case GroupStatsPath(group) => group }
    def requestStats(group: Option[Group], request: String): Option[Status] => Option[GeneralStats] =
      fileData.requestGeneralStats(Some(request), group, _)
    def path(group: Option[Group], request: String): List[String] = group.map(_.hierarchy).getOrElse(Nil) ::: request :: Nil

    // the stats of each path of an assertion, or none when the run doesn't have its path
    val statsByPath: List[(AssertionPath, Option[List[Option[Status] => Option[GeneralStats]]])] =
      (AssertionPath.Global -> Some(List(fileData.requestGeneralStats(None, None, _)))) ::
        (AssertionPath.ForAll -> Some(requests.map { case (group, request) => requestStats(group, request) })) ::
        (AssertionPath.Details(List("unknown")) -> None) ::
        requests.map { case (group, request) => AssertionPath.Details(path(group, request)) -> Some(List(requestStats(group, request))) } :::
        groups.map(group => AssertionPath.Details(group.hierarchy) -> Some(List(fileData.groupCumulatedResponseTimeGeneralStats(group, _))))
    val targets = List(
      Target.Count(CountMetric.FailedRequests),
      Target.Percent(CountMetric.SuccessfulRequests),
      Target.Time(TimeMetric.ResponseTime, Stat.Percentile(95)),
      Target.MeanRequestsPerSecond
    )
    val cases = for {
      (path, maybeStats) <- statsByPath
      target <- targets
    } yield Assertion(path, target, Condition.Lt(1000)) -> maybeStats.map(_.map(expectedValue(target, _)))

    val mappedSlos = cases.map { case (assertion, _) => AssertionToSlo.toSlo(assertion) }
    val results = SloEvaluator.evaluate(mappedSlos, fileData.fetch(SloEvaluator.queries(mappedSlos))).map {
      case SloResult.Evaluated(_, results) => Some(results.map(_.actualValue))
      case SloResult.Unresolved(_, _)      => None
      case SloResult.NotEvaluated(slo)     => fail(s"$slo is not evaluated")
    }

    results shouldBe cases.map { case (_, expected) => expected }
  }
}
