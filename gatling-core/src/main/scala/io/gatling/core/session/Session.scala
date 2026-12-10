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

package io.gatling.core.session

import scala.annotation.tailrec
import scala.reflect.ClassTag

import io.gatling.commons.NotNothing
import io.gatling.commons.stats.{ KO, OK, Status }
import io.gatling.commons.util.{ TypeCaster, TypeHelper }
import io.gatling.commons.validation._
import io.gatling.core.action.Action
import io.gatling.core.protocol.ExitHook
import io.gatling.core.session.el.ElMessages
import io.gatling.core.stats.message.ResponseTimings
import io.gatling.core.util.NameGen

import com.typesafe.scalalogging.Logger
import io.netty.channel.EventLoop

private[gatling] object SessionPrivateAttributes {
  private val PrivateAttributePrefix = "gatling."

  def isAttributePrivate(attributeName: String): Boolean = attributeName.startsWith(PrivateAttributePrefix)

  def generatePrivateAttribute(base: String): String = PrivateAttributePrefix + base

  def generateUniquePrivateAttribute(base: String): String = generatePrivateAttribute(NameGen.genName(base))
}

final case class SessionAttribute(session: Session, key: String) {
  def as[T: TypeCaster: ClassTag: NotNothing]: T = session.attributes.get(key) match {
    case Some(value) => TypeHelper.cast[T](key, value)
    case _           => throw new NoSuchElementException(ElMessages.undefinedSessionAttribute(key).message)
  }
  def asOption[T: TypeCaster: ClassTag: NotNothing]: Option[T] = session.attributes.get(key).map(TypeHelper.cast[T](key, _))
  def validate[T: TypeCaster: ClassTag: NotNothing]: Validation[T] = session.attributes.get(key) match {
    case Some(value) => TypeHelper.validate[T](key, value)
    case _           => ElMessages.undefinedSessionAttribute(key)
  }
}

object Session {
  // here and not in the Session instances, that are copied on every update
  private val logger: Logger = Logger(classOf[Session])

  val MarkAsFailedUpdate: Session => Session = _.markAsFailed
  val Identity: Session => Session = identity
  val NothingOnExit: Session => Unit = _ => ()

  private[session] def timestampName(counterName: String) = "timestamp." + counterName
  private[session] def durationName(counterName: String) = "duration." + counterName
  private[session] def sequenceName(counterName: String) = "sequence." + counterName
  private[session] def timesName(counterName: String) = "times." + counterName

  /**
   * The attribute names of a time based loop: an exitASAP loop evaluates its condition before every action it contains, so they're computed once per loop
   */
  private[core] final class TimeBasedLoopAttributes(counterName: String) {
    val timestamp: String = timestampName(counterName)
    val duration: String = durationName(counterName)
  }

  def apply(
      scenario: String,
      userId: Long,
      eventLoop: EventLoop
  ): Session =
    apply(scenario, userId, Session.NothingOnExit, eventLoop)

  private[core] def apply(
      scenario: String,
      userId: Long,
      onExit: Session => Unit,
      eventLoop: EventLoop
  ): Session =
    Session(
      scenario = scenario,
      userId = userId,
      attributes = Map.empty,
      baseStatus = OK,
      blockStack = Nil,
      onExit = onExit,
      eventLoop: EventLoop
    )
}

/**
 * Session class representing the session passing through a scenario for a given user
 *
 * This session stores all needed data between requests
 *
 * @constructor
 *   creates a new session
 * @param scenario
 *   the name of the current scenario
 * @param userId
 *   the id of the current user
 * @param attributes
 *   the map that stores all values needed
 * @param baseStatus
 *   the status when not in a TryMax blocks hierarchy
 * @param blockStack
 *   the block stack
 * @param onExit
 *   hook to execute once the user reaches the exit
 */
final case class Session(
    scenario: String,
    userId: Long,
    attributes: Map[String, Any],
    baseStatus: Status,
    blockStack: List[Block],
    onExit: Session => Unit,
    eventLoop: EventLoop
) {
  import Session._

  def apply(name: String): SessionAttribute = SessionAttribute(this, name)
  def setAll(newAttributes: (String, Any)*): Session = copy(attributes = attributes ++ newAttributes)
  def setAll(newAttributes: Iterable[(String, Any)]): Session = copy(attributes = attributes ++ newAttributes)
  def set(key: String, value: Any): Session = copy(attributes = attributes + (key -> value))
  def remove(key: String): Session = if (contains(key)) copy(attributes = attributes - key) else this
  def removeAll(keys: String*): Session = keys.foldLeft(this)(_ remove _)
  def contains(attributeKey: String): Boolean = attributes.contains(attributeKey)

  /**
   * For Gatling's own private attributes, read on the hot path of every request: `attributes.get(key).map(_.asInstanceOf[T])` allocates up to 2 Options that
   * the JIT doesn't eliminate. The result must be null checked on the spot and never leak to user code.
   *
   * @return
   *   the attribute, or null if it's undefined
   */
  private[gatling] def attributeOrNull[T >: Null](key: String): T = attributes.getOrElse(key, null).asInstanceOf[T]

  def reset: Session = {
    val newAttributes =
      if (blockStack.isEmpty) {
        // not in a block
        attributes.view.filterKeys(SessionPrivateAttributes.isAttributePrivate)
      } else {
        val counterNames: Set[String] = blockStack.view.collect { case loopBlock: LoopBlock => loopBlock.counterName }.to(Set)
        if (counterNames.isEmpty) {
          // no counter based blocks (only groups)
          attributes.view.filterKeys(SessionPrivateAttributes.isAttributePrivate)
        } else {
          val timestampNames: Set[String] = counterNames.map(timestampName)
          val durationNames: Set[String] = counterNames.map(durationName)
          val sequenceNames: Set[String] = counterNames.map(sequenceName)
          val timesNames: Set[String] = counterNames.map(timesName)
          attributes.view.filterKeys(key =>
            counterNames.contains(key) ||
              timestampNames.contains(key) ||
              durationNames.contains(key) ||
              sequenceNames.contains(key) ||
              timesNames.contains(key) ||
              SessionPrivateAttributes.isAttributePrivate(key)
          )
        }
      }
    copy(attributes = newAttributes.to(Map))
  }

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  def loopCounterValue(counterName: String): Int = attributes(counterName).asInstanceOf[Int]

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  def loopTimestampValue(counterName: String): Long = attributes(timestampName(counterName)).asInstanceOf[Long]

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  private[core] def loopDurationValue(counterName: String): Long = attributes(durationName(counterName)).asInstanceOf[Long]

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  private[core] def isWithinLoopDuration(loop: Session.TimeBasedLoopAttributes, nowMillis: Long): Boolean =
    nowMillis - attributes(loop.timestamp).asInstanceOf[Long] <= attributes(loop.duration).asInstanceOf[Long]

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  private[core] def loopSequenceValue(counterName: String): IndexedSeq[Any] = attributes(sequenceName(counterName)).asInstanceOf[IndexedSeq[Any]]

  @SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
  private[core] def loopTimesValue(counterName: String): Int = attributes(timesName(counterName)).asInstanceOf[Int]

  @SuppressWarnings(Array("org.wartremover.warts.ListAppend"))
  private[gatling] def enterGroup(groupName: String, nowMillis: Long): Session = {
    val newGroups = groups match {
      case Nil => groupName :: Nil
      case l   => l :+ groupName
    }
    copy(blockStack = GroupBlock(newGroups, nowMillis, 0, OK, forcedStatus = false) :: blockStack)
  }

  private[core] def exitGroup(tail: List[Block]): Session = copy(blockStack = tail)

  @tailrec
  private def isInGroup(stack: List[Block]): Boolean =
    stack match {
      case Nil                  => false
      case (_: GroupBlock) :: _ => true
      case _ :: tail            => isInGroup(tail)
    }

  // called for every request: outside of a group, eg merely in a loop, there's nothing to update, so don't rebuild the block stack and copy the Session
  def logGroupRequestTimings(startTimestamp: Long, endTimestamp: Long): Session =
    if (!isInGroup(blockStack)) {
      this
    } else {
      val responseTime = ResponseTimings.responseTime(startTimestamp, endTimestamp)
      copy(blockStack = blockStack.map {
        case g: GroupBlock => g.copy(cumulatedResponseTime = g.cumulatedResponseTime + responseTime)
        case b             => b
      })
    }

  // read for every request, to log its stats: plain loop instead of collectFirst, that allocates an Iterator and an Option
  def groups: List[String] = {
    @tailrec
    def groupsRec(stack: List[Block]): List[String] =
      stack match {
        case Nil                  => Nil
        case (g: GroupBlock) :: _ => g.groups
        case _ :: tail            => groupsRec(tail)
      }
    groupsRec(blockStack)
  }

  private[core] def enterTryMax(counterName: String, loopAction: Action, times: Int) =
    copy(
      blockStack = TryMaxBlock(counterName, loopAction, OK) :: blockStack,
      attributes = attributes
        .updated(counterName, 0)
        .updated(timesName(counterName), times)
    )

  private[core] def exitTryMax(counterName: String, status: Status, tail: List[Block]): Session =
    copy(blockStack = tail).updateStatus(status).removeCounter(counterName)

  def isFailed: Boolean = baseStatus == KO || blockStack.exists {
    case TryMaxBlock(_, _, KO) => true
    case _                     => false
  }

  def status: Status = if (isFailed) KO else OK

  private def failStatusUntilClosestTryMaxBlock: List[Block] = {
    var firstTryMaxBlockNotReached = true
    blockStack.map {
      case tryMaxBlock: TryMaxBlock if firstTryMaxBlockNotReached && tryMaxBlock.status == OK =>
        firstTryMaxBlockNotReached = false
        tryMaxBlock.copy(status = KO)
      case groupBlock: GroupBlock if firstTryMaxBlockNotReached && groupBlock.status == OK && !groupBlock.forcedStatus =>
        groupBlock.copy(status = KO)
      case b => b
    }
  }

  private def restoreClosestTryMaxBlockStatus: List[Block] = {
    var firstTryMaxBlockNotReached = true
    blockStack.map {
      case tryMaxBlock: TryMaxBlock if firstTryMaxBlockNotReached && tryMaxBlock.status == KO =>
        firstTryMaxBlockNotReached = false
        tryMaxBlock.copy(status = OK)
      case b => b
    }
  }

  private def updateStatus(newStatus: Status): Session =
    if (newStatus == OK) {
      markAsSucceeded
    } else {
      markAsFailed
    }

  private def isWithinTryMax: Boolean = blockStack.exists(_.isInstanceOf[TryMaxBlock])

  def markAsSucceeded: Session =
    if (isWithinTryMax) {
      copy(blockStack = restoreClosestTryMaxBlockStatus)
    } else if (baseStatus == KO) {
      copy(baseStatus = OK)
    } else {
      this
    }

  def markAsFailed: Session =
    if (baseStatus == KO && blockStack.isEmpty) {
      this
    } else {
      val updatedStatus = if (isWithinTryMax) baseStatus else KO
      copy(baseStatus = updatedStatus, blockStack = failStatusUntilClosestTryMaxBlock)
    }

  /**
   * Force the status of the innermost group to succeeded, leaving the virtual user's status and the enclosing groups untouched. A forced status is final: the
   * last `markGroupAs*` call wins over failures that happen afterwards. Does nothing outside a group.
   */
  def markGroupAsSucceeded: Session = forceGroupsStatus(OK, innermostGroupOnly = true, groupName = None)

  /**
   * Force the status of the innermost group to failed, leaving the virtual user's status and the enclosing groups untouched. A forced status is final: the last
   * `markGroupAs*` call wins. Does nothing outside a group.
   */
  def markGroupAsFailed: Session = forceGroupsStatus(KO, innermostGroupOnly = true, groupName = None)

  /**
   * Force the status of the innermost open group with the given name to succeeded. Same semantics as [[markGroupAsSucceeded]]. Does nothing if no such group is
   * open.
   */
  def markGroupAsSucceededByName(groupName: String): Session = forceGroupsStatus(OK, innermostGroupOnly = true, groupName = Some(groupName))

  /**
   * Force the status of the innermost open group with the given name to failed. Same semantics as [[markGroupAsFailed]]. Does nothing if no such group is open.
   */
  def markGroupAsFailedByName(groupName: String): Session = forceGroupsStatus(KO, innermostGroupOnly = true, groupName = Some(groupName))

  /**
   * Force the status of all the open groups to succeeded. Same semantics as [[markGroupAsSucceeded]]. Does nothing outside a group.
   */
  def markAllGroupsAsSucceeded: Session = forceGroupsStatus(OK, innermostGroupOnly = false, groupName = None)

  /**
   * Force the status of all the open groups to failed. Same semantics as [[markGroupAsFailed]]. Does nothing outside a group.
   */
  def markAllGroupsAsFailed: Session = forceGroupsStatus(KO, innermostGroupOnly = false, groupName = None)

  /**
   * @return
   *   if the innermost group's status is failed, false outside a group
   */
  def isGroupFailed: Boolean = blockStack.collectFirst { case g: GroupBlock => g.status == KO }.getOrElse(false)

  private def forceGroupsStatus(status: Status, innermostGroupOnly: Boolean, groupName: Option[String]): Session = {
    var remaining = true
    var changed = false
    val newBlockStack = blockStack.map {
      case g: GroupBlock if remaining && groupName.forall(g.groups.lastOption.contains) =>
        remaining = !innermostGroupOnly
        if (g.status == status && g.forcedStatus) {
          g
        } else {
          changed = true
          g.copy(status = status, forcedStatus = true)
        }
      case b => b
    }
    if (changed) copy(blockStack = newBlockStack) else this
  }

  private def newBlockStack(counterName: String, condition: Expression[Boolean], exitAction: Action, exitASAP: Boolean): List[Block] = {
    val newBlock =
      if (exitASAP) {
        ExitAsapLoopBlock(counterName, condition, exitAction)
      } else {
        ExitOnCompleteLoopBlock(counterName)
      }
    newBlock :: blockStack
  }

  private[core] def enterLoop(counterName: String, condition: Expression[Boolean], exitAction: Action, exitASAP: Boolean): Session =
    copy(
      blockStack = newBlockStack(counterName, condition, exitAction, exitASAP),
      attributes = attributes.updated(counterName, 0)
    )

  private[core] def enterTimeBasedLoop(
      counterName: String,
      condition: Expression[Boolean],
      exitAction: Action,
      exitASAP: Boolean,
      nowMillis: Long,
      durationMillis: Long
  ): Session =
    copy(
      blockStack = newBlockStack(counterName, condition, exitAction, exitASAP),
      attributes = attributes
        .updated(counterName, 0)
        .updated(timestampName(counterName), nowMillis)
        .updated(durationName(counterName), durationMillis)
    )

  private[core] def enterForeachLoop(
      counterName: String,
      condition: Expression[Boolean],
      exitAction: Action,
      sequence: IndexedSeq[Any]
  ): Session =
    copy(
      blockStack = newBlockStack(counterName, condition, exitAction, exitASAP = false),
      attributes = attributes
        .updated(counterName, 0)
        .updated(sequenceName(counterName), sequence)
    )

  private[core] def enterRepeatLoop(
      counterName: String,
      condition: Expression[Boolean],
      exitAction: Action,
      times: Int
  ): Session =
    copy(
      blockStack = newBlockStack(counterName, condition, exitAction, exitASAP = false),
      attributes = attributes
        .updated(counterName, 0)
        .updated(timesName(counterName), times)
    )

  private[core] def exitLoop(counterName: String, tail: List[Block]): Session =
    copy(blockStack = tail).removeCounter(counterName)

  private[core] def incrementCounter(counterName: String): Session =
    attributes.get(counterName) match {
      case Some(counterValue: Int) => copy(attributes = attributes.updated(counterName, counterValue + 1))
      case _                       =>
        logger.error(s"incrementCounter called but attribute for counterName $counterName is missing, please report.")
        this
    }

  private[core] def removeCounter(counterName: String): Session =
    attributes.get(counterName) match {
      case None =>
        logger.error(s"removeCounter called but attribute for counterName $counterName is missing, please report.")
        this
      case _ =>
        copy(attributes =
          attributes - counterName - timestampName(counterName) - durationName(counterName) - sequenceName(counterName) - timesName(counterName)
        )
    }

  private[core] def exit(): Unit = onExit(this)

  /** Runs the exit hook, then `done`, possibly asynchronously, see [[io.gatling.core.protocol.ProtocolComponents.onExitAsync]]. */
  private[core] def exitAsync(done: () => Unit): Unit =
    onExit match {
      case hook: ExitHook => hook.applyAsync(this, done)
      case sync           =>
        sync(this)
        done()
    }
}
