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

package io.gatling.core.check

import java.{ util => ju }

import scala.annotation.tailrec

import io.gatling.commons.validation._
import io.gatling.core.session.{ Expression, Session }

object Check {
  type PreparedCache = ju.Map[Any, Any]

  // sized so that it doesn't get resized for the handful of Preparers the checks of a response typically use
  def newPreparedCache: PreparedCache =
    new ju.HashMap(4)

  def applyChecks[R](response: R, session: Session, checks: List[Check[R]]): (Session, Option[Failure]) = {
    val preparedCache: PreparedCache =
      if (checks.sizeIs > 1) {
        newPreparedCache
      } else {
        null
      }

    applyChecks(response, session, checks, preparedCache)
  }

  def applyChecks[R](response: R, session: Session, checks: List[Check[R]], preparedCache: PreparedCache): (Session, Option[Failure]) = {
    @tailrec
    def applyChecksRec(currentSession: Session, checks: List[Check[R]], failure: Option[Failure]): (Session, Option[Failure]) =
      checks match {
        case Nil => (currentSession, failure)

        case check :: tail =>
          check.check(response, currentSession, preparedCache) match {
            case Success(checkResult) =>
              val newSession = checkResult.update(currentSession)
              applyChecksRec(newSession, tail, failure)

            case f: Failure =>
              applyChecksRec(currentSession, tail, if (failure.isDefined) failure else Some(f))
          }
      }

    applyChecksRec(session, checks, None)
  }

  /**
   * Apply the postChecks, in order, on the Session resulting from the regular checks. A postCheck that returns a Failure or throws makes the processing fail
   * with its message, unless a previous check or postCheck already failed, in which case the first failure is kept.
   */
  def applyPostChecks(session: Session, failure: Option[Failure], postChecks: List[Expression[Session]]): (Session, Option[Failure]) = {
    @tailrec
    def applyPostChecksRec(currentSession: Session, postChecks: List[Expression[Session]], failure: Option[Failure]): (Session, Option[Failure]) =
      postChecks match {
        case Nil => (currentSession, failure)

        case postCheck :: tail =>
          safely()(postCheck(currentSession)) match {
            case Success(newSession) => applyPostChecksRec(newSession, tail, failure)
            case f: Failure          => applyPostChecksRec(currentSession, tail, if (failure.isDefined) failure else Some(f))
          }
      }

    applyPostChecksRec(session, postChecks, failure)
  }

  abstract class ConditionalCheck[R](condition: Option[(R, Session) => Validation[Boolean]]) extends Check[R] {
    override def checkIf(condition: Expression[Boolean]): Check[R] = checkIf((_: R, session: Session) => condition(session))

    protected def check0(response: R, session: Session, preparedCache: Check.PreparedCache): Validation[CheckResult]

    override def check(response: R, session: Session, preparedCache: Check.PreparedCache): Validation[CheckResult] =
      condition match {
        case Some(cond) =>
          cond(response, session) match {
            case Success(boolean) =>
              if (boolean) {
                check0(response, session, preparedCache)
              } else {
                CheckResult.NoopCheckResultSuccess
              }
            case failure: Failure => failure
          }
        case _ => check0(response, session, preparedCache)
      }
  }

  final case class Simple[R](
      f: (R, Session, Check.PreparedCache) => Validation[CheckResult],
      condition: Option[(R, Session) => Validation[Boolean]]
  ) extends ConditionalCheck[R](condition) {
    override def checkIf(condition: (R, Session) => Validation[Boolean]): Check[R] = copy(condition = Some(condition))

    override protected def check0(response: R, session: Session, preparedCache: Check.PreparedCache): Validation[CheckResult] =
      f(response, session, preparedCache)
  }

  final case class Default[R, P, X](
      preparer: Preparer[R, P],
      extractorExpression: Expression[Extractor[P, X]],
      validatorExpression: Expression[Validator[X]],
      logActualValueInError: Boolean,
      customName: Option[String],
      condition: Option[(R, Session) => Validation[Boolean]],
      saveAs: Option[String],
      preparedSubset: Option[PreparedSubset]
  ) extends ConditionalCheck[R](condition)
      with PreparedCheck[R] {
    override type Prepared = P

    override def checkIf(condition: (R, Session) => Validation[Boolean]): Check[R] = copy(condition = Some(condition))

    override def withPreparer(preparer: Preparer[R, P]): Default[R, P, X] = copy(preparer = preparer)

    private val unbuiltName: String = customName.getOrElse("Check")

    // only used in error messages
    private def builtName(extractor: Extractor[P, X], validator: Validator[X]): String =
      customName.getOrElse(s"${extractor.name}.${extractor.arity}.${validator.name}")

    // on the hot path of every response: plain pattern matching instead of a for comprehension, so no closure is allocated when the check passes
    protected def check0(response: R, session: Session, preparedCache: Check.PreparedCache): Validation[CheckResult] =
      extractorExpression(session) match {
        case Success(extractor) =>
          validatorExpression(session) match {
            case Success(validator) =>
              prepare(response, preparedCache) match {
                case Success(prepared) =>
                  extractor(prepared) match {
                    case Success(actual) =>
                      validator(actual, logActualValueInError) match {
                        case Success(matched) => Success(new CheckResult(matched, saveAs))
                        case Failure(message) => Failure(s"${builtName(extractor, validator)}, $message")
                      }
                    case Failure(message) => Failure(s"${builtName(extractor, validator)} extraction crashed: $message")
                  }
                case Failure(message) => Failure(s"${builtName(extractor, validator)} preparation crashed: $message")
              }
            case Failure(message) => Failure(s"$unbuiltName validator resolution crashed: $message")
          }
        case Failure(message) => Failure(s"$unbuiltName extractor resolution crashed: $message")
      }
  }
}

trait Check[R] {
  def check(response: R, session: Session, preparedCache: Check.PreparedCache): Validation[CheckResult]
  def checkIf(condition: Expression[Boolean]): Check[R]
  def checkIf(condition: (R, Session) => Validation[Boolean]): Check[R]
}

object CheckResult {
  val NoopCheckResultSuccess: Validation[CheckResult] = new CheckResult(None, None).success
}

final case class CheckResult(extractedValue: Option[Any], saveAs: Option[String]) {
  def update(session: Session): Session =
    saveAs match {
      case Some(key) =>
        extractedValue match {
          case Some(value) => session.set(key, value)
          case _           => session
        }
      case _ => session
    }
}

trait UntypedCheckIfMaker[C <: Check[_]] {
  def make(thenCheck: C, condition: Expression[Boolean]): C
}

trait TypedCheckIfMaker[R, C <: Check[R]] {
  def make(thenCheck: C, condition: (R, Session) => Validation[Boolean]): C
}
