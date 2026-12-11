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

package io.gatling.core.scenario

import scala.concurrent.duration.FiniteDuration

import io.gatling.commons.stats.assertion.Assertion
import io.gatling.core.{ CoreComponents, GatlingModules }
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.controller.inject.PopulationFlows
import io.gatling.core.controller.throttle.{ ThrottleStep, Throttling, Throttlings }
import io.gatling.core.pause._
import io.gatling.core.protocol.{ Protocol, ProtocolComponentsRegistries, Protocols }
import io.gatling.core.session.Expression
import io.gatling.core.slo.Slo
import io.gatling.core.structure.PopulationBuilder
import io.gatling.shared.model.{ slo => model }

object Simulation {
  private[gatling] def params(
      name: String,
      _populationBuilders: List[PopulationBuilder],
      _globalProtocols: Protocols,
      _assertions: Seq[Assertion],
      _slos: Seq[Slo],
      _maxDuration: Option[FiniteDuration],
      _globalPauseType: PauseType,
      _globalThrottleSteps: Iterable[ThrottleStep],
      _before: Option[() => Unit],
      _after: Option[() => Unit]
  ): SimulationParams = {
    require(!_populationBuilders.contains(null), "Populations can't contain null elements. Forward reference issue?")
    require(_populationBuilders.nonEmpty, "No scenario configured, make sure to call setUp.")

    val allPopulationBuilders = PopulationBuilder.flatten(_populationBuilders)

    allPopulationBuilders.foreach { scn =>
      require(scn.scenarioBuilder.name.nonEmpty, "Scenario name cannot be empty")
      require(scn.scenarioBuilder.actionBuilders.nonEmpty, s"Scenario ${scn.scenarioBuilder.name} is empty")
    }

    val duplicates =
      allPopulationBuilders
        .groupBy(_.scenarioBuilder.name)
        .collect { case (name, scns) if scns.sizeIs > 1 => name }
    require(duplicates.isEmpty, s"Scenario names must be unique but found duplicates: $duplicates")

    val maxDuration = {
      val globalThrottleMaxDuration = ThrottleStep.duration(_globalThrottleSteps)
      val scenarioThrottlingMaxDurations = allPopulationBuilders.map(populationBuilder => ThrottleStep.duration(populationBuilder.scenarioThrottleSteps))
      (_maxDuration :: globalThrottleMaxDuration :: scenarioThrottlingMaxDurations).flatten.minOption
    }

    val sloErrors = _slos.flatMap(slo => model.Slo.validate(slo.definition).map(error => s"$slo: $error"))
    require(sloErrors.isEmpty, s"Invalid SLOs: ${sloErrors.mkString(", ")}")

    new SimulationParams(
      name,
      _populationBuilders,
      _globalProtocols,
      _globalPauseType,
      _globalThrottleSteps,
      maxDuration,
      _assertions,
      _slos.map(_.definition),
      _before,
      _after
    )
  }
}

abstract class Simulation {
  private var _populationBuilders: List[PopulationBuilder] = Nil
  private var _globalProtocols: Protocols = Map.empty
  private var _assertions: Seq[Assertion] = Nil
  private var _slos: Seq[Slo] = Nil
  private var _maxDuration: Option[FiniteDuration] = None
  private var _globalPauseType: PauseType = Constant
  private var _globalThrottleSteps: Iterable[ThrottleStep] = Nil
  private var _beforeSteps: List[() => Unit] = Nil
  private var _afterSteps: List[() => Unit] = Nil

  final def before(step: => Unit): Unit =
    _beforeSteps +:= (() => step)

  final def after(step: => Unit): Unit =
    _afterSteps +:= (() => step)

  final def setUp(populationBuilders: PopulationBuilder*): SetUp = setUp(populationBuilders.toList)

  final def setUp(populationBuilders: List[PopulationBuilder]): SetUp = {
    require(_populationBuilders.isEmpty, "setUp can only be called once")
    _populationBuilders = populationBuilders
    new SetUp
  }

  final class SetUp {
    def protocols(ps: Protocol*): SetUp = protocols(ps.toList)

    def protocols(ps: Iterable[Protocol]): SetUp = {
      _globalProtocols = _globalProtocols ++ Protocol.indexByType(ps)
      this
    }

    @deprecated("Use slos(...) with slo instead", "3.17.0")
    def assertions(asserts: Assertion*): SetUp = assertions(asserts.toList)

    @deprecated("Use slos(...) with slo instead", "3.17.0")
    def assertions(asserts: Iterable[Assertion]): SetUp = {
      _assertions = _assertions ++ asserts
      this
    }

    def slos(slos: Slo*): SetUp = this.slos(slos.toList)

    def slos(slos: Iterable[Slo]): SetUp = {
      _slos = _slos ++ slos
      this
    }

    def maxDuration(duration: FiniteDuration): SetUp = {
      _maxDuration = Some(duration)
      this
    }

    def throttle(throttleSteps: ThrottleStep*): SetUp = throttle(throttleSteps.toList)

    def throttle(throttleSteps: Iterable[ThrottleStep]): SetUp = {
      _globalThrottleSteps = throttleSteps
      this
    }

    def disablePauses: SetUp = pauses(Disabled)
    def constantPauses: SetUp = pauses(Constant)
    def exponentialPauses: SetUp = pauses(Exponential)
    def customPauses(custom: Expression[Long]): SetUp = pauses(new Custom(custom))
    def uniformPauses(plusOrMinus: Double): SetUp = pauses(new UniformPercentage(plusOrMinus))
    def uniformPauses(plusOrMinus: FiniteDuration): SetUp = pauses(new UniformDuration(plusOrMinus))
    def pauses(pauseType: PauseType): SetUp = {
      _globalPauseType = pauseType
      this
    }
    def normalPausesWithStdDevDuration(stdDev: FiniteDuration): SetUp = pauses(new NormalWithStdDevDuration(stdDev))
    def normalPausesWithPercentageDuration(stdDevPercent: Double): SetUp = pauses(new NormalWithPercentageDuration(stdDevPercent))
  }

  private[gatling] def params: SimulationParams =
    Simulation.params(
      getClass.getName,
      _populationBuilders,
      _globalProtocols,
      _assertions,
      _slos,
      _maxDuration,
      _globalPauseType,
      _globalThrottleSteps,
      Option.when(_beforeSteps.nonEmpty)(() => _beforeSteps.reverse.foreach(_.apply())),
      Option.when(_afterSteps.nonEmpty)(() => _afterSteps.reverse.foreach(_.apply()))
    )
}

object SimulationParams {
  // Open-source Gatling counts a browser step as a request, Gatling Enterprise does not.
  // So an assertion would give different results in the two products.
  private[scenario] def requireNoBrowserAssertions(assertions: Seq[Assertion], usedGatlingModules: Set[String]): Unit =
    require(
      assertions.isEmpty || !usedGatlingModules.contains(GatlingModules.Browser),
      "Assertions are not supported in gatling-browser simulations. Replace assertions(...) with slos(...)."
    )
}

final class SimulationParams(
    val name: String,
    val rootPopulationBuilders: List[PopulationBuilder],
    val globalProtocols: Protocols,
    val globalPauseType: PauseType,
    val globalThrottleSteps: Iterable[ThrottleStep],
    val maxDuration: Option[FiniteDuration],
    val assertions: Seq[Assertion],
    val slos: Seq[model.Slo],
    val before: Option[() => Unit],
    val after: Option[() => Unit]
) {
  private def buildPopulation(
      populationBuilder: PopulationBuilder,
      coreComponents: CoreComponents,
      protocolComponentsRegistries: ProtocolComponentsRegistries
  ): PopulationFlows.TopDownNode[String, Population] =
    populationBuilder.build(coreComponents, protocolComponentsRegistries, globalPauseType, globalThrottleSteps.nonEmpty)

  def populationFlows(coreComponents: CoreComponents): PopulationFlows[String, Population] = {
    val protocolComponentsRegistries = new ProtocolComponentsRegistries(coreComponents, globalProtocols)
    val populationFlows = PopulationFlows.fromTopDownNodes(rootPopulationBuilders.map(buildPopulation(_, coreComponents, protocolComponentsRegistries)))
    // Building the populations loads the protocol components, which GatlingModules detects.
    SimulationParams.requireNoBrowserAssertions(assertions, GatlingModules.detectUsed())
    populationFlows
  }

  def throttlings(configuration: GatlingConfiguration): Throttlings = {
    val globalThrottling = Throttling.of(globalThrottleSteps)

    val allPopulationBuilders = PopulationBuilder.flatten(rootPopulationBuilders)

    val scenarioThrottlings: Map[String, Throttling] = allPopulationBuilders.flatMap { populationBuilder =>
      Throttling
        .of(populationBuilder.scenarioThrottleSteps)
        .map(t => populationBuilder.scenarioBuilder.name -> t)
    }.toMap

    Throttlings(globalThrottling, scenarioThrottlings)
  }
}
