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

package io.gatling.charts.component

import io.gatling.charts.slo.SloMessages
import io.gatling.charts.util.HtmlHelper._
import io.gatling.shared.model.slo.SloResult

private[charts] final class SloTableComponent(sloResults: List[SloResult]) extends Component {
  override def js: String = """
	    $('#container_exceptions').sortable('#container_exceptions');
    """

  private def line(sloResult: SloResult, index: Int): String = {
    val outcome = SloMessages.outcome(sloResult)
    val resultStyle = outcome match {
      case SloMessages.Outcome.Met => "ok"
      case _                       => "ko"
    }

    s"""
       |<tr>
       |  <td class="error-col-1 $resultStyle total">
       |    ${SloMessages.describe(sloResult.slo).htmlEscape}
       |    <span class="value" style="display:none">$index</span>
       |  </td>
       |  <td class="error-col-1 $resultStyle total">${SloMessages.detail(sloResult).htmlEscape}</td>
       |  <td class="error-col-2 value $resultStyle total">${outcome.label}</td>
       |</tr>""".stripMargin
  }

  override def html: String =
    if (sloResults.isEmpty) {
      ""
    } else {
      s"""<div class="statistics extensible-geant collapsed">
    <div class="title">
        SLOs
    </div>
    <table id="container_assertions" class="statistics-in extensible-geant">
        <thead>
            <tr>
                <th id="assert-col-1" class="header sortable"><span>SLO</span></th>
                <th id="assert-col-1" class="header sortable"><span>Result</span></th>
                <th id="assert-col-2" class="header sortable"><span>Status</span></th>
            </tr>
        </thead>
		<tbody>
		    ${sloResults.zipWithIndex.map { case (sloResult, index) => line(sloResult, index) }.mkString}
		</tbody>
    </table>
</div>
"""
    }

  override def jsFiles: Seq[String] = Nil
}
