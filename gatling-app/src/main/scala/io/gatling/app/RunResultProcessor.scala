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

package io.gatling.app

import java.nio.file.Path

import io.gatling.app.cli.StatusCode
import io.gatling.charts.report.{ ReportsGenerationInputs, ReportsGenerator }
import io.gatling.charts.slo.SloMessages
import io.gatling.charts.stats.{ LogFileData, LogFileReader }
import io.gatling.core.cli.GatlingArgs
import io.gatling.core.config.GatlingConfiguration
import io.gatling.shared.model.slo.{ AssertionToSlo, SloEvaluator, SloResult }

private final class RunResultProcessor(gatlingArgs: GatlingArgs, configuration: GatlingConfiguration) {
  def processRunResult(runResult: RunResult): StatusCode =
    // [e]
    //
    //
    //
    // [e]
    initLogFileData(runResult) match {
      case Some(logFileData) =>
        // Assertions are evaluated as the SLOs they map to, with the SLOs of the simulation.
        val slos = logFileData.assertions.map(AssertionToSlo.toSlo) ++ logFileData.runInfo.slos
        val sloResults = SloEvaluator.evaluate(slos, logFileData.fetch(SloEvaluator.queries(slos)))
        generateReports(runResult.runId, logFileData, sloResults)
        runStatus(sloResults)

      case _ =>
        StatusCode.Success
    }

  private def resultsDirectory: Path =
    gatlingArgs.resultsDirectory.getOrElse(throw new IllegalArgumentException("Can't generate reports if resultsDirectory is not set"))

  private def initLogFileData(runResult: RunResult): Option[LogFileData] =
    if (reportsGenerationEnabled || runResult.hasAssertions) {
      val start = System.currentTimeMillis()
      println("Parsing log file(s)...")
      val logFileData = LogFileReader(runResult.runId, resultsDirectory, configuration).read()
      println(s"Parsing log file(s) done in ${(System.currentTimeMillis() - start) / 1000}s.")
      Some(logFileData)
    } else {
      None
    }

  private def reportsGenerationEnabled: Boolean =
    gatlingArgs.reportsOnly.isDefined || (configuration.data.fileDataWriterEnabled && !gatlingArgs.noReports)

  private def generateReports(runId: String, logFileData: LogFileData, sloResults: List[SloResult]): Unit =
    if (reportsGenerationEnabled) {
      println("Generating reports...")
      val reportsGenerationInputs = new ReportsGenerationInputs(runId, logFileData, sloResults)
      val indexFile = new ReportsGenerator(configuration.data.zoneId, configuration.core.charset, resultsDirectory, configuration.reports)
        .generateFor(reportsGenerationInputs)
      println(s"Reports generated, please open the following file: ${indexFile.toUri}")
    }

  private def runStatus(sloResults: List[SloResult]): StatusCode = {
    sloResults.flatMap(SloMessages.consoleLines).foreach(println)
    if (sloResults.exists(SloMessages.failsRun)) StatusCode.AssertionsFailed else StatusCode.Success
  }
}
