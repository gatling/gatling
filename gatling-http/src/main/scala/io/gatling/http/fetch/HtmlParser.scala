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

package io.gatling.http.fetch

import java.util.Locale

import scala.collection.mutable
import scala.util.control.NonFatal

import io.gatling.commons.util.Throwables._
import io.gatling.core.check.css.Lagarto
import io.gatling.http.client.referrer.ReferrerPolicy
import io.gatling.http.client.uri.Uri
import io.gatling.http.util.HttpHelper

import com.typesafe.scalalogging.StrictLogging
import jodd.lagarto.{ EmptyTagVisitor, Tag, TagType }

private[fetch] sealed abstract class RawResource {
  def rawUrl: String

  /**
   * @return
   *   the policy the element's referrerpolicy attribute defines, if valid
   */
  def referrerPolicy: Option[ReferrerPolicy]
  def uri(rootURI: Uri): Option[Uri] = HttpHelper.resolveFromUriSilently(rootURI, rawUrl)
  protected def referrer: ResourceReferrer = referrerPolicy.fold(ResourceReferrer.Page)(policy => ResourceReferrer(None, Some(policy)))
  def toEmbeddedResource(rootURI: Uri): Option[ConcurrentResource]
}
private[fetch] final case class CssRawResource(rawUrl: String, referrerPolicy: Option[ReferrerPolicy]) extends RawResource {
  def toEmbeddedResource(rootURI: Uri): Option[ConcurrentResource] = uri(rootURI).map(CssResource(_, referrer))
}
private[fetch] final case class RegularRawResource(rawUrl: String, referrerPolicy: Option[ReferrerPolicy]) extends RawResource {
  def toEmbeddedResource(rootURI: Uri): Option[ConcurrentResource] = uri(rootURI).map(BasicResource(_, referrer))
}

private[fetch] final case class HtmlResources(rawResources: Seq[RawResource], base: Option[String])

private[gatling] object HtmlParser extends StrictLogging {
  private val AppletTagName = "applet"
  private val BaseTagName = "base"
  private val BgsoundTagName = "bgsound"
  private val BodyTagName = "body"
  private val EmbedTagName = "embed"
  private val ImgTagName = "img"
  private val InputTagName = "input"
  private val LinkTagName = "link"
  private val ObjectTagName = "object"
  private val StyleTagName = "style"

  private val ArchiveAttribute = "archive"
  private val BackgroundAttribute = "background"
  private val CodeAttribute = "code"
  private val CodeBaseAttribute = "codebase"
  private val DataAttribute = "data"
  private val HrefAttribute = "href"
  private val ReferrerPolicyAttribute = "referrerpolicy"
  private val RelAttribute = "rel"
  private val SrcAttribute = "src"
  private val StyleAttribute = StyleTagName
  private val StylesheetRelValue = "stylesheet"
  private val PrefetchRelValue = "prefetch"
  private val IconRelValue = "icon"
  private val ShortcutIconRelValue = "shortcut icon"

  private def logException(htmlContent: Array[Char], e: Throwable): Unit =
    if (logger.underlying.isDebugEnabled)
      logger.debug(
        s"""HTML parser crashed, there's a chance your page wasn't proper HTML:
>>>>>>>>>>>>>>>>>>>>>>>
${new String(htmlContent)}
<<<<<<<<<<<<<<<<<<<<<<<""",
        e
      )
    else
      logger.error(
        s"HTML parser crashed: ${e.rootMessage}, there's a chance your page wasn't proper HTML, enable debug on 'io.gatling.http.fetch' logger to get the HTML content",
        e
      )
}

class HtmlParser extends StrictLogging {
  import HtmlParser._

  private var inStyle = false

  private def parseHtml(htmlContent: Array[Char]): HtmlResources = {
    var base: Option[String] = None
    val rawResources = mutable.ArrayBuffer.empty[RawResource]

    val visitor: EmptyTagVisitor = new EmptyTagVisitor {
      def addResource(tag: Tag, attributeName: String, factory: (String, Option[ReferrerPolicy]) => RawResource): Unit =
        Option(tag.getAttributeValue(attributeName)).foreach { url =>
          rawResources += factory(url.toString, None)
        }

      // like Chrome, only img, script and link elements, amongst the ones resources are inferred from, honor the referrerpolicy attribute
      def addResourceWithReferrerPolicy(tag: Tag, attributeName: String, factory: (String, Option[ReferrerPolicy]) => RawResource): Unit =
        Option(tag.getAttributeValue(attributeName)).foreach { url =>
          val referrerPolicy = Option(tag.getAttributeValue(ReferrerPolicyAttribute)).flatMap(value => Option(ReferrerPolicy.fromAttribute(value.toString)))
          rawResources += factory(url.toString, referrerPolicy)
        }

      override def script(tag: Tag, body: CharSequence): Unit =
        addResourceWithReferrerPolicy(tag, SrcAttribute, RegularRawResource)

      override def text(text: CharSequence): Unit =
        if (inStyle)
          rawResources ++= CssParser.extractStyleImportsUrls(text).map(CssRawResource(_, None))

      override def tag(tag: Tag): Unit = {
        def codeBase(): Option[CharSequence] = Option(tag.getAttributeValue(CodeBaseAttribute))

        def prependCodeBase(codeBase: CharSequence, url: String): String =
          if (url.startsWith("http")) {
            url
          } else if (codeBase.charAt(codeBase.length()) != '/') {
            s"$codeBase/$url"
          } else {
            s"$codeBase$url"
          }

        def processTag(): Unit =
          tag.getType match {
            case TagType.START | TagType.SELF_CLOSING =>
              if (tag.nameEquals(StyleTagName)) {
                inStyle = true
              } else if (tag.nameEquals(BaseTagName)) {
                base = Option(tag.getAttributeValue(HrefAttribute)).map(_.toString)
              } else if (tag.nameEquals(LinkTagName)) {
                Option(tag.getAttributeValue(RelAttribute)).map(_.toString.toLowerCase(Locale.ROOT)) match {
                  case Some(StylesheetRelValue) =>
                    addResourceWithReferrerPolicy(tag, HrefAttribute, CssRawResource)
                  case Some(PrefetchRelValue) if tag.getAttributeValue(HrefAttribute).toString.contains(".css") =>
                    addResourceWithReferrerPolicy(tag, HrefAttribute, CssRawResource)
                  case Some(IconRelValue) | Some(ShortcutIconRelValue) | Some(PrefetchRelValue) =>
                    addResourceWithReferrerPolicy(tag, HrefAttribute, RegularRawResource)
                  case _ =>
                }
              } else if (tag.nameEquals(ImgTagName)) {
                addResourceWithReferrerPolicy(tag, SrcAttribute, RegularRawResource)
              } else if (
                tag.nameEquals(BgsoundTagName) ||
                tag.nameEquals(EmbedTagName) ||
                tag.nameEquals(InputTagName)
              ) {
                addResource(tag, SrcAttribute, RegularRawResource)
              } else if (tag.nameEquals(BodyTagName)) {
                addResource(tag, BackgroundAttribute, RegularRawResource)
              } else if (tag.nameEquals(AppletTagName)) {
                val code = tag.getAttributeValue(CodeAttribute).toString
                val archives = Option(tag.getAttributeValue(ArchiveAttribute)).map(_.toString.split(",").view.map(_.trim).to(Seq))

                val appletResources = archives.getOrElse(code :: Nil).iterator
                val appletResourcesUrls = codeBase() match {
                  case Some(cb) => appletResources.map(prependCodeBase(cb, _))
                  case _        => appletResources
                }
                rawResources ++= appletResourcesUrls.map(RegularRawResource(_, None))
              } else if (tag.nameEquals(ObjectTagName)) {
                Option(tag.getAttributeValue(DataAttribute)).foreach { data =>
                  val objectResourceUrl = codeBase() match {
                    case Some(cb) => prependCodeBase(cb, data.toString)
                    case _        => data.toString
                  }
                  rawResources += RegularRawResource(objectResourceUrl, None)
                }
              } else {
                Option(tag.getAttributeValue(StyleAttribute)).foreach { style =>
                  val styleUrls = CssParser.extractInlineStyleImageUrls(style).map(RegularRawResource(_, None))
                  rawResources ++= styleUrls
                }
              }

            case TagType.END =>
              if (inStyle && tag.nameEquals(StyleTagName))
                inStyle = false

            case _ =>
          }

        processTag()
      }
    }

    try {
      Lagarto.newLagartoParser(htmlContent).parse(visitor)
    } catch { case NonFatal(e) => logException(htmlContent, e) }
    HtmlResources(rawResources.toSeq, base)
  }

  def getEmbeddedResources(documentURI: Uri, htmlContent: Array[Char]): List[ConcurrentResource] = {
    val htmlResources = parseHtml(htmlContent)

    val rootURI = htmlResources.base.map(Uri.create(documentURI, _)).getOrElse(documentURI)

    htmlResources.rawResources.view.distinct
      .filterNot(res => res.rawUrl.isEmpty || res.rawUrl.charAt(0) == '#' || res.rawUrl.startsWith("data:"))
      .flatMap(_.toEmbeddedResource(rootURI).toList)
      .to(List)
  }
}
