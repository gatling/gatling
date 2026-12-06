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

package io.gatling.http.engine.response

import scala.util.control.NonFatal

import io.gatling.commons.stats.{ KO, OK, Status }
import io.gatling.commons.util.Clock
import io.gatling.commons.util.Throwables._
import io.gatling.core.session.Session
import io.gatling.http.cache.HttpCaches
import io.gatling.http.cors.Cors
import io.gatling.http.engine.tx.HttpTx
import io.gatling.http.response.{ HttpFailure, HttpResult, Response }

import com.typesafe.scalalogging.StrictLogging

/**
 * What the actual request needs a CORS preflight for
 */
final case class CorsPreflight(origin: String, method: String, unsafeHeaderNames: List[String], include: Boolean)

/**
 * Handles the response to the CORS preflight of the actual request. The preflight is reported in the stats on its own, then either the actual request is sent,
 * with the preflight result cached, or it fails without being sent.
 */
final class CorsPreflightResponseProcessor(
    preflightTx: HttpTx,
    preflight: CorsPreflight,
    httpCaches: HttpCaches,
    statsProcessor: StatsProcessor,
    clock: Clock,
    onAllowed: Session => Unit,
    onRejected: (Session, String) => Unit
) extends ResponseProcessor
    with StrictLogging {

  private def updateSessionStats(startTimestamp: Long, endTimestamp: Long, status: Status): Session = {
    // resources run concurrently: start from the aggregator's session as it is now, not as it was when the preflight was sent
    val session = preflightTx.currentSession
    if (preflightTx.silent) {
      session
    } else {
      val sessionWithUpdatedStatus = if (status == KO) session.markAsFailed else session
      // resources' timings are logged by their aggregator as a whole
      if (preflightTx.resourceTx.isEmpty) sessionWithUpdatedStatus.logGroupRequestTimings(startTimestamp, endTimestamp) else sessionWithUpdatedStatus
    }
  }

  private def reject(result: HttpResult, error: String): Unit = {
    val session = updateSessionStats(result.startTimestamp, result.endTimestamp, KO)
    statsProcessor.reportStats(preflightTx.fullRequestName, session, KO, result, Some(error))
    onRejected(session, error)
  }

  override def onComplete(result: HttpResult): Unit =
    result match {
      case response: Response =>
        val check =
          try {
            Cors.checkPreflightResponse(
              response.status.code,
              response.headers,
              preflight.origin,
              preflight.include,
              preflight.method,
              preflight.unsafeHeaderNames,
              clock.nowMillis
            )
          } catch {
            case NonFatal(t) =>
              logger.error(s"Crashed while checking CORS preflight response ${response.status} request=${preflightTx.fullRequestName}", t)
              Left(t.detailedMessage)
          }

        check match {
          case Right(preflightResult) =>
            val session = updateSessionStats(response.startTimestamp, response.endTimestamp, OK)
            statsProcessor.reportStats(preflightTx.fullRequestName, session, OK, response, None)
            onAllowed(httpCaches.cacheCorsPreflight(session, preflight.origin, preflightTx.request.clientRequest.getUri, preflightResult))

          case Left(error) => reject(response, error)
        }

      case failure: HttpFailure => reject(failure, failure.errorMessage)
    }
}
