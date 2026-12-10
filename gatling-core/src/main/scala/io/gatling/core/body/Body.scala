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

package io.gatling.core.body

import java.io.InputStream
import java.nio.charset.Charset

import scala.collection.immutable.ArraySeq

import io.gatling.commons.util.CompositeByteArrayInputStream
import io.gatling.commons.validation._
import io.gatling.core.session._
import io.gatling.core.session.el.{ ElCompiler, ElParserException, StaticPart }
import io.gatling.netty.util.StringWithCachedBytes
import io.gatling.shared.util.StringBuilderPool

sealed trait Body

sealed trait BodyWithStringExpression extends Body with Expression[String]
sealed trait BodyWithBytesExpression extends Body with Expression[Array[Byte]]

final case class StringBody(string: Expression[String], charset: Charset) extends BodyWithStringExpression {
  override def apply(session: Session): Validation[String] = string(session)
}

object RawFileBody {
  def apply(filePath: Expression[String], rawFileBodies: RawFileBodies): RawFileBody =
    new RawFileBody(rawFileBodies.asResourceAndCachedBytes(filePath))
}

final case class RawFileBody(resourceAndCachedBytes: Expression[ResourceAndCachedBytes]) extends BodyWithBytesExpression {
  override def apply(session: Session): Validation[Array[Byte]] =
    resourceAndCachedBytes(session).map { case ResourceAndCachedBytes(resource, cachedBytes) => cachedBytes.getOrElse(resource.bytes) }
}

final case class ByteArrayBody(bytes: Expression[Array[Byte]]) extends BodyWithBytesExpression {
  override def apply(session: Session): Validation[Array[Byte]] =
    bytes(session)
}

object ElBody {
  sealed trait Part extends Product with Serializable
  object Part {
    final case class Static(stringWithCachedBytes: StringWithCachedBytes) extends Part
    final case class Dynamic(string: Expression[String], charset: Charset) extends Part
  }

  @throws[ElParserException]
  private[body] def toParts(string: String, charset: Charset): List[ElBody.Part] =
    ElCompiler.parse(string).map {
      case StaticPart(string) => Part.Static(new StringWithCachedBytes(string, charset))
      case part               =>
        // the most common case: the part is already a String, no need for a new Success
        val string: Expression[String] = part(_) match {
          case success @ Success(_: String) => success.asInstanceOf[Validation[String]]
          case Success(value)               => Success(value.toString)
          case failure: Failure             => failure
        }
        Part.Dynamic(string, charset)
    }

  def apply(string: String, charset: Charset): BodyWithStringExpression =
    ElBody(toParts(string, charset).expressionSuccess)
}

final case class ElBody(partsE: Expression[List[ElBody.Part]]) extends BodyWithStringExpression {
  // plain loops instead of folding Validations: no Success nor closure per part
  override def apply(session: Session): Validation[String] =
    partsE(session) match {
      case Success(parts) =>
        val sb = StringBuilderPool.DEFAULT.get()
        var remaining = parts
        var failure: Failure = null
        while (remaining.nonEmpty && failure == null) {
          remaining.head match {
            case ElBody.Part.Static(stringWithCachedBytes) => sb.append(stringWithCachedBytes.string)
            case ElBody.Part.Dynamic(stringE, _)           =>
              stringE(session) match {
                case Success(string) => sb.append(string)
                case f: Failure      => failure = f
              }
          }
          remaining = remaining.tail
        }
        if (failure == null) Success(sb.toString) else failure

      case failure: Failure => failure
    }

  def asStringWithCachedBytes: Expression[Seq[StringWithCachedBytes]] =
    session =>
      partsE(session) match {
        case Success(parts) =>
          val chunks = new Array[StringWithCachedBytes](parts.size)
          var i = 0
          var remaining = parts
          var failure: Failure = null
          while (remaining.nonEmpty && failure == null) {
            remaining.head match {
              case ElBody.Part.Static(stringWithCachedBytes) => chunks(i) = stringWithCachedBytes
              case ElBody.Part.Dynamic(stringE, charset)     =>
                stringE(session) match {
                  case Success(string) => chunks(i) = new StringWithCachedBytes(string, charset)
                  case f: Failure      => failure = f
                }
            }
            i += 1
            remaining = remaining.tail
          }
          if (failure == null) Success(ArraySeq.unsafeWrapArray(chunks)) else failure

        case failure: Failure => failure
      }

  def asStream: Expression[InputStream] =
    asStringWithCachedBytes.map(stringWithCachedBytes => new CompositeByteArrayInputStream(stringWithCachedBytes.map(_.bytes)))
}

final case class InputStreamBody(is: Expression[InputStream]) extends Body

object PebbleStringBody {
  def apply(string: String, charset: Charset): BodyWithStringExpression = {
    val template = Pebble.getStringTemplate(string)
    StringBody(session => template.flatMap(Pebble.evaluateTemplate(_, session)), charset)
  }
}

object PebbleFileBody {
  def apply(filePath: Expression[String], pebbleFileBodies: PebbleFileBodies, charset: Charset): BodyWithStringExpression = {
    val template = pebbleFileBodies.asTemplate(filePath)
    StringBody(session => template(session).flatMap(Pebble.evaluateTemplate(_, session)), charset)
  }
}
