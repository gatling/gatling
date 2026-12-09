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

package io.gatling.http.request.builder

import java.{ util => ju }
import java.nio.charset.Charset

import scala.jdk.CollectionConverters._
import scala.util.control.NonFatal

import io.gatling.commons.util.Throwables._
import io.gatling.commons.validation._
import io.gatling.core.config.GatlingConfiguration
import io.gatling.core.session._
import io.gatling.http.auth.DigestAuthSupport
import io.gatling.http.cache.{ BaseUrlSupport, HttpCaches, LocalAddressSupport }
import io.gatling.http.client.{ Request, RequestBuilder => ClientRequestBuilder }
import io.gatling.http.client.proxy.{ HttpProxyServer, ProxyServer, SocksProxyServer }
import io.gatling.http.client.realm.DigestRealm
import io.gatling.http.client.uri.{ Uri, UriEncoder }
import io.gatling.http.cookie.CookieSupport
import io.gatling.http.cors.{ Cors, Credentials }
import io.gatling.http.protocol.{ HttpProtocol, HttpProxy, HttpsProxy, Proxy, Socks4Proxy, Socks5Proxy }
import io.gatling.http.referer.RefererHandling
import io.gatling.http.util.HttpHelper

import com.typesafe.scalalogging.LazyLogging
import io.netty.handler.codec.http.{ DefaultHttpHeaders, EmptyHttpHeaders, HttpHeaderNames, HttpHeaders }
import io.netty.util.AsciiString

object RequestExpressionBuilder {
  private val BuildRequestErrorMapper: String => String = "Failed to build request: " + _

  private def mergeCaseInsensitive[T](left: Map[CharSequence, T], right: Map[CharSequence, T]): Map[CharSequence, T] =
    right.foldLeft(left) { case (acc, (key, value)) =>
      val targetKey = acc.keySet.find(_.toString.equalsIgnoreCase(key.toString)).getOrElse(key)
      acc.updated(targetKey, value)
    }
}

abstract class RequestExpressionBuilder(
    commonAttributes: CommonAttributes,
    httpCaches: HttpCaches,
    httpProtocol: HttpProtocol,
    configuration: GatlingConfiguration
) extends LazyLogging {
  import RequestExpressionBuilder._

  protected val charset: Charset = configuration.core.charset
  protected val headers: Map[CharSequence, Expression[String]] = {
    val rawHeaders =
      if (commonAttributes.ignoreProtocolHeaders) {
        mergeCaseInsensitive(Map.empty, commonAttributes.headers)
      } else {
        val uniqueProtocolHeaders = mergeCaseInsensitive(Map.empty, httpProtocol.requestPart.headers)
        mergeCaseInsensitive(uniqueProtocolHeaders, commonAttributes.headers)
      }

    configureHeaders(rawHeaders)
  }

  protected def configureHeaders(rawHeaders: Map[CharSequence, Expression[String]]): Map[CharSequence, Expression[String]] =
    rawHeaders

  private val refererHeaderIsUndefined: Boolean = !headers.keys.exists(AsciiString.contentEqualsIgnoreCase(_, HttpHeaderNames.REFERER))

  // only an Origin header set by the user (on the request or the protocol) makes a request subject to CORS, not the one autoOrigin derives from the referrer
  protected val hasOriginHeader: Boolean = headers.keys.exists(AsciiString.contentEqualsIgnoreCase(_, HttpHeaderNames.ORIGIN))

  /**
   * @return
   *   the credentials mode if the built requests are subject to CORS
   */
  def cors: Option[Credentials] = None
  private val fixUrlEncoding: Boolean = !commonAttributes.disableUrlEncoding.getOrElse(httpProtocol.requestPart.disableUrlEncoding)

  private val baseUrl: Session => Option[String] = protocolBaseUrl

  protected def protocolBaseUrl: Session => Option[String] =
    BaseUrlSupport.httpBaseUrl(httpProtocol)

  protected def protocolBaseUrls: List[String] =
    httpProtocol.baseUrls

  protected def isAbsoluteUrl(url: String): Boolean =
    HttpHelper.isAbsoluteHttpUrl(url)

  private def resolveRelativeAgainstBaseUrl(relativeUrl: String, baseUrl: Option[String]): Validation[Uri] =
    baseUrl match {
      case Some(base) =>
        val fullUrl = base + relativeUrl
        try {
          Uri.create(fullUrl).success
        } catch {
          // don't use safe in order to save lambda instances
          case NonFatal(e) => s"url $fullUrl can't be parsed into an Uri: ${e.rootMessage}".failure
        }
      case _ => s"No baseUrl defined but provided url is relative : $relativeUrl".failure
    }

  private def makeAbsolute(session: Session, url: String): Validation[Uri] =
    if (isAbsoluteUrl(url))
      Uri.create(url).success
    else
      resolveRelativeAgainstBaseUrl(url, baseUrl(session))

  private val buildURI: Expression[Uri] = {
    val queryParams = commonAttributes.queryParams

    commonAttributes.urlOrURI match {
      case Left(StaticValueExpression(staticUrl)) if (protocolBaseUrls.sizeIs <= 1 || isAbsoluteUrl(staticUrl)) && queryParams.isEmpty =>
        if (isAbsoluteUrl(staticUrl)) {
          UriEncoder.uriEncoder(fixUrlEncoding).encode(Uri.create(staticUrl), ju.Collections.emptyList()).expressionSuccess
        } else {
          val uriV = resolveRelativeAgainstBaseUrl(staticUrl, protocolBaseUrls.headOption)
            .map(uri => UriEncoder.uriEncoder(fixUrlEncoding).encode(uri, ju.Collections.emptyList()))
          _ => uriV
        }

      case Left(url) =>
        // url is not static, or multiple baseUrl, or queryParams
        session =>
          for {
            resolvedUrl <- url(session)
            absoluteUri <- makeAbsolute(session, resolvedUrl)
            resolvedQueryParams <- resolveParamJList(queryParams, session)
          } yield UriEncoder.uriEncoder(fixUrlEncoding).encode(absoluteUri, resolvedQueryParams)

      case Right(uri) =>
        uri.expressionSuccess
    }
  }

  private val maybeProxy = commonAttributes.proxy.orElse(httpProtocol.proxyPart.proxy)
  private val proxyProtocolEnabled =
    httpProtocol.proxyPart.proxyProtocolSourceIpV4Address.isDefined || httpProtocol.proxyPart.proxyProtocolSourceIpV6Address.isDefined
  private def configureProxy(session: Session, requestBuilder: ClientRequestBuilder): Validation[_] = {
    def computeProxyServer(proxy: Proxy): Validation[ProxyServer] =
      for {
        basicRealm <- resolveOptionalExpression(proxy.basicRealm, session)
        connectHeaders <-
          if (proxy.connectHeaders.isEmpty) {
            EmptyHttpHeaders.INSTANCE.success
          } else {
            proxy.connectHeaders.foldLeft((new DefaultHttpHeaders(false): HttpHeaders).success) { case (accV, (headerName, headerValue)) =>
              for {
                acc <- accV
                resolvedHeaderValue <- headerValue(session)
              } yield acc.add(headerName, resolvedHeaderValue)
            }
          }
      } yield proxy.proxyType match {
        case HttpProxy   => new HttpProxyServer(proxy.host, proxy.port, basicRealm.orNull, false, connectHeaders)
        case HttpsProxy  => new HttpProxyServer(proxy.host, proxy.port, basicRealm.orNull, true, connectHeaders)
        case Socks4Proxy => new SocksProxyServer(proxy.host, proxy.port, basicRealm.orNull, false)
        case Socks5Proxy => new SocksProxyServer(proxy.host, proxy.port, basicRealm.orNull, true)
      }

    maybeProxy match {
      case Some(proxy) =>
        if (httpProtocol.proxyPart.proxyExceptions.contains(requestBuilder.getUri.getHost)) {
          Validation.unit
        } else {
          val requestBuilderWithProxyServerV = computeProxyServer(proxy).map(requestBuilder.setProxyServer)
          if (proxyProtocolEnabled) {
            for {
              requestBuilderWithProxyServer <- requestBuilderWithProxyServerV
              proxyProtocolSourceIpV4AddressOpt <- resolveOptionalExpression(httpProtocol.proxyPart.proxyProtocolSourceIpV4Address, session)
              proxyProtocolSourceIpV6AddressOpt <- resolveOptionalExpression(httpProtocol.proxyPart.proxyProtocolSourceIpV6Address, session)
            } yield requestBuilderWithProxyServer
              .setProxyProtocolSourceIpV4Address(proxyProtocolSourceIpV4AddressOpt.orNull)
              .setProxyProtocolSourceIpV6Address(proxyProtocolSourceIpV6AddressOpt.orNull)
          } else {
            requestBuilderWithProxyServerV
          }
        }

      case _ =>
        Validation.unit
    }
  }

  private def configureCookies(session: Session, requestBuilder: ClientRequestBuilder): Unit = {
    val cookies = CookieSupport.getStoredCookies(session, requestBuilder.getUri)
    if (cookies.nonEmpty) {
      requestBuilder.setCookies(cookies.asJava)
    }
  }

  private val addRefererHeader = httpProtocol.requestPart.autoReferer && refererHeaderIsUndefined
  private val (staticHeaders, dynamicHeaders) = headers.toArray.partitionMap {
    case (key, StaticValueExpression(value)) => Left(key -> value)
    case other                               => Right(other)
  }
  private def configureHeaders(session: Session, requestBuilder: ClientRequestBuilder): Validation[_] = {
    staticHeaders.foreach { case (key, value) => requestBuilder.addHeader(key, value) }
    if (addRefererHeader) {
      // the Referer and Origin headers are computed from it when the request is built, as they depend on the referrer policy
      RefererHandling.getStoredReferrer(session).foreach(requestBuilder.setReferrer)
    }
    if (dynamicHeaders.isEmpty) {
      Validation.unit
    } else {
      dynamicHeaders.foldLeft(requestBuilder.success) { case (requestBuilder, (key, value)) =>
        for {
          rb <- requestBuilder
          value <- value(session)
        } yield rb.addHeader(key, value)
      }
    }
  }

  private val maybeRealm =
    if (commonAttributes.ignoreProtocolAuth) {
      commonAttributes.realm
    } else {
      commonAttributes.realm.orElse(httpProtocol.requestPart.realm)
    }
  private def configureRealm(session: Session, requestBuilder: ClientRequestBuilder, includeCredentials: Boolean): Validation[_] =
    maybeRealm match {
      case Some(realm) if includeCredentials =>
        realm(session).map {
          case digestRealm: DigestRealm =>
            requestBuilder.setRealm(DigestAuthSupport.realmWithAuthorizationGen(session, digestRealm))
          case other => requestBuilder.setRealm(other)
        }
      case _ => Validation.unit
    }

  private val hasLocalAddresses = httpProtocol.enginePart.localAddresses.nonEmpty
  private def configureLocalAddress(session: Session, requestBuilder: ClientRequestBuilder): Unit =
    if (hasLocalAddresses) {
      LocalAddressSupport.localAddresses(session).foreach(requestBuilder.setLocalAddresses)
    }

  private val signatureCalculators: List[(Request, Session) => Validation[Request]] =
    if (commonAttributes.ignoreProtocolSignatureCalculators) {
      commonAttributes.signatureCalculators
    } else {
      httpProtocol.requestPart.signatureCalculators ::: commonAttributes.signatureCalculators
    }

  private def configureSignatureCalculator(session: Session, requestBuilder: ClientRequestBuilder): Unit =
    if (signatureCalculators.nonEmpty) {
      requestBuilder.setSignatureCalculator { request =>
        signatureCalculators.foldLeft(request) { (newRequest, signatureCalculator) =>
          signatureCalculator(newRequest, session) match {
            case Failure(message) => throw new IllegalArgumentException(s"Failed to compute signature: $message")
            case Success(signed)  => signed
          }
        }
      }
    }

  protected def configureRequestTimeout(requestBuilder: ClientRequestBuilder): Unit

  protected def configureProtocolSpecific(session: Session, requestBuilder: ClientRequestBuilder): Validation[_]

  def build: Expression[Request] =
    session =>
      safely(BuildRequestErrorMapper) {
        for {
          uri <- buildURI(session)
          requestName <- commonAttributes.requestName(session)
          request <- buildRequest(session, uri, requestName)
        } yield request
      }

  /**
   * Build a request with this builder's attributes, except for its uri and name, e.g. for the inferred resources, that only differ by those
   */
  private[http] def build(session: Session, uri: Uri, requestName: String): Validation[Request] =
    safely(BuildRequestErrorMapper)(buildRequest(session, uri, requestName))

  private def buildRequest(session: Session, uri: Uri, requestName: String): Validation[Request] =
    for {
      method <- commonAttributes.method(session)
      nameResolver <- httpCaches.nameResolver(session) // note: DNS cache is supposed to be set early

      requestBuilder = {
        val rb = new ClientRequestBuilder(requestName, method, uri, nameResolver)
          .setDefaultCharset(charset)
          .setAutoOrigin(httpProtocol.requestPart.autoOrigin)

        configureRequestTimeout(rb)
        configureLocalAddress(session, rb)
        configureSignatureCalculator(session, rb)
        rb
      }

      _ <- configureProxy(session, requestBuilder)
      _ <- configureHeaders(session, requestBuilder)
      // resolved once the headers are, as it depends on the Origin header
      includeCredentials = cors.forall(Cors.includeCredentials(_, requestBuilder.getHeaders, uri))
      _ = if (includeCredentials) configureCookies(session, requestBuilder)
      _ <- configureRealm(session, requestBuilder, includeCredentials)
      _ <- configureProtocolSpecific(session, requestBuilder)
    } yield requestBuilder.build
}
