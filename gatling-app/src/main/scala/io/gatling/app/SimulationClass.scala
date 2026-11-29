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

import java.lang.reflect.Modifier

import io.gatling.core.scenario.{ Simulation, SimulationParams }
import io.gatling.core.slo.SloCode

sealed abstract class SimulationClass(clazz: Class[_]) extends Product with Serializable {
  def simpleName: String = clazz.getSimpleName
  def params: SimulationParams

  /** The syntax of the SLO code to show to the user, none when the language has no SLO API yet. */
  private[app] def sloSyntax: Option[SloCode.Syntax]
}

object SimulationClass {
  def fromClass(clazz: Class[_]): Option[SimulationClass] =
    if (clazz.isInterface || Modifier.isAbstract(clazz.getModifiers)) {
      None
    } else if (classOf[Simulation].isAssignableFrom(clazz)) {
      Some(SimulationClass.Scala(clazz.asInstanceOf[Class[Simulation]]))
    } else if (classOf[JavaSimulation].isAssignableFrom(clazz)) {
      val javaClass = clazz.asInstanceOf[Class[JavaSimulation]]
      if (clazz.getName == "io.gatling.js.JsSimulation") {
        val name = sys.props.getOrElse("gatling.js.simulation", throw new IllegalArgumentException("Missing JavaScript simulation name"))
        Some(SimulationClass.JavaScript(javaClass, name))
      } else {
        Some(SimulationClass.Java(javaClass))
      }
    } else {
      None
    }

  final case class Scala(clazz: Class[Simulation]) extends SimulationClass(clazz) {
    override def params: SimulationParams =
      clazz.getConstructor().newInstance().params

    override private[app] def sloSyntax: Option[SloCode.Syntax] = Some(SloCode.Syntax.Scala)
  }
  final case class Java(clazz: Class[JavaSimulation]) extends SimulationClass(clazz) {
    override def params: SimulationParams =
      clazz.getConstructor().newInstance().params(null)

    // The Kotlin compiler adds the kotlin.Metadata annotation to every class.
    override private[app] def sloSyntax: Option[SloCode.Syntax] =
      Some(if (clazz.getAnnotations.exists(_.annotationType.getName == "kotlin.Metadata")) SloCode.Syntax.Kotlin else SloCode.Syntax.Java)
  }
  final case class JavaScript(clazz: Class[JavaSimulation], simulationName: String) extends SimulationClass(clazz) {
    override def params: SimulationParams =
      clazz.getConstructor().newInstance().params(simulationName)

    // The JavaScript SDK has no SLO API yet.
    override private[app] def sloSyntax: Option[SloCode.Syntax] = None
  }
}
