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

package io.gatling.http.cors

import java.nio.charset.Charset
import java.util.Locale

import scala.collection.immutable.TreeSet
import scala.jdk.CollectionConverters._
import scala.util.control.NonFatal

import io.gatling.http.client.{ Request, RequestBuilder }
import io.gatling.http.client.uri.Uri

import io.netty.handler.codec.http.{ DefaultHttpHeaders, HttpHeaderNames, HttpHeaders, HttpMethod }
import io.netty.util.AsciiString

/**
 * A cached CORS-preflight result for an origin and a URL, as Chrome stores it: the allowed methods (case-sensitive) and header names (lower case) as listed by
 * the preflight response, whether the preflight was credentialed, and its expiry.
 */
final case class CorsPreflightResult(credentialed: Boolean, methods: Set[String], headerNames: Set[String], expires: Long) {

  // a wildcard only acts as a wildcard when the preflight isn't credentialed
  private def allowsMethod(method: String): Boolean =
    Cors.isSafelistedMethod(method) || methods.contains(method) || (!credentialed && methods.contains(Cors.Wildcard))

  // Chrome lets the wildcard cover Authorization, unlike the Fetch spec
  private def allowsHeaderNames(names: List[String]): Boolean =
    (!credentialed && headerNames.contains(Cors.Wildcard)) || names.forall(headerNames.contains)

  private[cors] def checkRequest(method: String, unsafeHeaderNames: List[String]): Option[String] =
    if (!allowsMethod(method)) {
      Some(s"method $method is not allowed by Access-Control-Allow-Methods")
    } else {
      unsafeHeaderNames.find(name => !allowsHeaderNames(name :: Nil)).map(name => s"request header $name is not allowed by Access-Control-Allow-Headers")
    }

  /**
   * @return
   *   true if this result can stand for a new preflight of this request: a credentialed result satisfies any credentials mode, a non-credentialed one doesn't
   *   satisfy include
   */
  def allows(method: String, unsafeHeaderNames: List[String], include: Boolean, now: Long): Boolean =
    expires > now && (credentialed || !include) && allowsMethod(method) && allowsHeaderNames(unsafeHeaderNames)
}

/**
 * The CORS protocol (https://fetch.spec.whatwg.org/#http-cors-protocol) as Chrome implements it.
 */
object Cors {
  val PreflightSuffix = " Preflight"
  val NullOrigin = "null"
  val Wildcard = "*"

  // https://w3c.github.io/webappsec-fetch-metadata/, not in Netty's HttpHeaderNames
  val SecFetchMode: AsciiString = AsciiString.cached("sec-fetch-mode")
  val SecFetchSite: AsciiString = AsciiString.cached("sec-fetch-site")
  val SecFetchDest: AsciiString = AsciiString.cached("sec-fetch-dest")
  private val SecFetchPrefix = "sec-fetch-"

  private val DefaultMaxAgeMillis = 5L * 1000
  private val MaxMaxAgeSeconds = 2L * 60 * 60
  private val MaxSafelistedValueLength = 128
  private val MaxSafelistedValuesLength = 1024

  private val SafelistedMethods = Set(HttpMethod.GET.name, HttpMethod.HEAD.name, HttpMethod.POST.name)
  private val SafelistedContentTypes = Set("application/x-www-form-urlencoded", "multipart/form-data", "text/plain")
  private val SimpleRange = """bytes=(\d+)-(\d*)""".r

  // headers set by the browser, not by the page's script, so they never trigger a preflight:
  // the Fetch forbidden request-header names, User-Agent, and headers Chrome only adds itself
  private val NonAuthorHeaderNames: Set[String] = Set(
    "accept-charset",
    "accept-encoding",
    "access-control-request-headers",
    "access-control-request-method",
    "connection",
    "content-length",
    "cookie",
    "cookie2",
    "date",
    "dnt",
    "expect",
    "host",
    "keep-alive",
    "origin",
    "referer",
    "set-cookie",
    "te",
    "trailer",
    "transfer-encoding",
    "upgrade",
    "via",
    "user-agent",
    "upgrade-insecure-requests",
    "priority"
  )

  private def isAuthorHeader(lowerCaseName: String): Boolean =
    !NonAuthorHeaderNames.contains(lowerCaseName) && !lowerCaseName.startsWith("sec-") && !lowerCaseName.startsWith("proxy-")

  def isSafelistedMethod(method: String): Boolean = SafelistedMethods.contains(method)

  private def isCorsUnsafeRequestHeaderByte(c: Char): Boolean =
    (c < 0x20 && c != '\t') || c == 0x7f || "\"():<>?@[\\]{}".indexOf(c) >= 0

  private def isLanguageChar(c: Char): Boolean =
    (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || " *,-.;=".indexOf(c) >= 0

  private def isSimpleRange(value: String): Boolean =
    value match {
      case SimpleRange(start, end) =>
        end.isEmpty || ((start.toLongOption, end.toLongOption) match {
          case (Some(s), Some(e)) => s <= e
          case _                  => false
        })
      case _ => false
    }

  // https://fetch.spec.whatwg.org/#cors-safelisted-request-header
  private def isCorsSafelistedRequestHeader(lowerCaseName: String, value: String): Boolean =
    value.length <= MaxSafelistedValueLength && (lowerCaseName match {
      case "accept"                               => !value.exists(isCorsUnsafeRequestHeaderByte)
      case "accept-language" | "content-language" => value.forall(isLanguageChar)
      case "content-type"                         =>
        !value.exists(isCorsUnsafeRequestHeaderByte) && SafelistedContentTypes.contains(value.takeWhile(_ != ';').trim.toLowerCase(Locale.ROOT))
      case "range" => isSimpleRange(value)
      case _       => false
    })

  /**
   * https://fetch.spec.whatwg.org/#cors-unsafe-request-header-names, restricted to the headers a page's script could have set
   *
   * @param headers
   *   the request headers
   * @param realm
   *   if the request has a realm, its Authorization header comes from the browser's credentials, not from the script
   * @return
   *   the lower case names, sorted and deduplicated, as listed in Access-Control-Request-Headers
   */
  def corsUnsafeRequestHeaderNames(headers: HttpHeaders, realm: Boolean): List[String] = {
    var unsafe = TreeSet.empty[String]
    var safelisted = List.empty[String]
    var safelistedValuesLength = 0
    headers.iteratorAsString().asScala.foreach { entry =>
      val name = entry.getKey.toLowerCase(Locale.ROOT)
      if (isAuthorHeader(name) && !(realm && name == "authorization")) {
        val value = entry.getValue
        if (isCorsSafelistedRequestHeader(name, value)) {
          safelisted = name :: safelisted
          safelistedValuesLength += value.length
        } else {
          unsafe += name
        }
      }
    }
    if (safelistedValuesLength > MaxSafelistedValuesLength) {
      unsafe ++= safelisted
    }
    unsafe.toList
  }

  // https://html.spec.whatwg.org/multipage/browsers.html#ascii-serialisation-of-an-origin
  def serializeOrigin(uri: Uri): String = {
    val sb = new java.lang.StringBuilder(uri.getScheme).append("://").append(uri.getHost)
    if (uri.getPort != -1 && uri.getPort != uri.getSchemeDefaultPort) {
      sb.append(':').append(uri.getPort)
    }
    sb.toString
  }

  def isSameOrigin(origin: String, uri: Uri): Boolean =
    origin != NullOrigin && (try {
      val originUri = Uri.create(origin)
      originUri.getScheme.equalsIgnoreCase(uri.getScheme) &&
      originUri.getHost.equalsIgnoreCase(uri.getHost) &&
      originUri.getExplicitPort == uri.getExplicitPort
    } catch {
      case NonFatal(_) => false
    })

  /**
   * @return
   *   the origin of the request if it's cross-origin, so a CORS request when CORS is enabled for it. A hand-written preflight, carrying
   *   Access-Control-Request-Method, is never a CORS request.
   */
  def crossOrigin(headers: HttpHeaders, uri: Uri): Option[String] = {
    val origin = headers.get(HttpHeaderNames.ORIGIN)
    if (origin == null || headers.contains(HttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD) || isSameOrigin(origin, uri)) {
      None
    } else {
      Some(origin)
    }
  }

  def crossOrigin(request: Request): Option[String] = crossOrigin(request.getHeaders, request.getUri)

  /**
   * @return
   *   whether a request with this credentials mode carries cookies and HTTP authentication, and stores its response's cookies. A hand-written preflight,
   *   carrying Access-Control-Request-Method, never does, like the preflights browsers send.
   */
  def includeCredentials(credentials: Credentials, headers: HttpHeaders, uri: Uri): Boolean =
    !headers.contains(HttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD) && (credentials match {
      case Credentials.Include    => true
      case Credentials.SameOrigin => crossOrigin(headers, uri).isEmpty
      case Credentials.Omit       => false
    })

  def includeCredentials(cors: Option[Credentials], request: Request): Boolean =
    cors.forall(includeCredentials(_, request.getHeaders, request.getUri))

  private def headerValue(headers: HttpHeaders, name: CharSequence): Option[String] = {
    val values = headers.getAll(name)
    if (values.isEmpty) None else Some(values.asScala.mkString(", "))
  }

  /**
   * https://fetch.spec.whatwg.org/#cors-check
   *
   * @return
   *   the reason of the failure, if any
   */
  def checkResponse(headers: HttpHeaders, origin: String, include: Boolean): Option[String] =
    headerValue(headers, HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN) match {
      case None                                           => Some(s"no Access-Control-Allow-Origin header for origin $origin")
      case Some(Wildcard) if !include                     => None
      case Some(Wildcard)                                 => Some("Access-Control-Allow-Origin is * while the credentials mode is include")
      case Some(allowedOrigin) if allowedOrigin != origin =>
        Some(s"Access-Control-Allow-Origin $allowedOrigin doesn't match origin $origin")
      case _ if include && !headerValue(headers, HttpHeaderNames.ACCESS_CONTROL_ALLOW_CREDENTIALS).contains("true") =>
        Some("Access-Control-Allow-Credentials isn't true while the credentials mode is include")
      case _ => None
    }

  private def isTokenChar(c: Char): Boolean =
    (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || "!#$%&'*+-.^_`|~".indexOf(c) >= 0

  // like Chrome: comma-separated, trimmed, empty elements ignored, any non-token element is invalid
  private def parseAllowList(headers: HttpHeaders, name: CharSequence, lowerCase: Boolean): Either[String, Set[String]] =
    headerValue(headers, name) match {
      case None        => Right(Set.empty)
      case Some(value) =>
        val elements = value.split(',').iterator.map(_.trim).filter(_.nonEmpty).toList
        if (elements.forall(_.forall(isTokenChar))) {
          Right(elements.map(element => if (lowerCase) element.toLowerCase(Locale.ROOT) else element).toSet)
        } else {
          Left(s"invalid $name $value")
        }
    }

  // like Chrome: 5s when absent or unparsable, negative means no caching, capped to 2h
  private def maxAgeMillis(headers: HttpHeaders): Long =
    Option(headers.get(HttpHeaderNames.ACCESS_CONTROL_MAX_AGE)).flatMap(_.toLongOption) match {
      case Some(seconds) if seconds < 0 => 0
      case Some(seconds)                => math.min(seconds, MaxMaxAgeSeconds) * 1000
      case _                            => DefaultMaxAgeMillis
    }

  /**
   * https://fetch.spec.whatwg.org/#cors-preflight-fetch
   *
   * @return
   *   the preflight result to cache if the preflight allows the actual request, otherwise the reason of the failure
   */
  def checkPreflightResponse(
      status: Int,
      headers: HttpHeaders,
      origin: String,
      include: Boolean,
      method: String,
      unsafeHeaderNames: List[String],
      now: Long
  ): Either[String, CorsPreflightResult] =
    if (status < 200 || status > 299) {
      Left(s"preflight response status is $status")
    } else {
      checkResponse(headers, origin, include) match {
        case Some(error) => Left(error)
        case _           =>
          for {
            methods <- parseAllowList(headers, HttpHeaderNames.ACCESS_CONTROL_ALLOW_METHODS, lowerCase = false)
            headerNames <- parseAllowList(headers, HttpHeaderNames.ACCESS_CONTROL_ALLOW_HEADERS, lowerCase = true)
            result = CorsPreflightResult(include, methods, headerNames, now + maxAgeMillis(headers))
            _ <- result.checkRequest(method, unsafeHeaderNames).toLeft(())
          } yield result
      }
    }

  /**
   * https://fetch.spec.whatwg.org/#cors-preflight-fetch, with Chrome's headers in Chrome's order. No cookies, no HTTP authentication, no body, no signature.
   * Sec-Fetch-* headers are only added when the actual request carries some, as Gatling doesn't generate them.
   */
  def preflightRequest(actualRequest: Request, origin: String, unsafeHeaderNames: List[String], defaultCharset: Charset): Request = {
    val actualHeaders = actualRequest.getHeaders
    val headers = new DefaultHttpHeaders(false)
    def copy(name: CharSequence): Unit = {
      val value = actualHeaders.get(name)
      if (value != null) {
        headers.add(name, value)
      }
    }

    copy(HttpHeaderNames.HOST)
    copy(HttpHeaderNames.CONNECTION)
    headers.add(HttpHeaderNames.ACCEPT, "*/*")
    headers.add(HttpHeaderNames.ACCESS_CONTROL_REQUEST_METHOD, actualRequest.getMethod.name)
    if (unsafeHeaderNames.nonEmpty) {
      headers.add(HttpHeaderNames.ACCESS_CONTROL_REQUEST_HEADERS, unsafeHeaderNames.mkString(","))
    }
    headers.add(HttpHeaderNames.ORIGIN, origin)
    copy(HttpHeaderNames.USER_AGENT)
    if (actualHeaders.names.asScala.exists(_.regionMatches(true, 0, SecFetchPrefix, 0, SecFetchPrefix.length))) {
      headers.add(SecFetchMode, "cors")
      copy(SecFetchSite)
      headers.add(SecFetchDest, "empty")
    }
    copy(HttpHeaderNames.REFERER)
    copy(HttpHeaderNames.ACCEPT_ENCODING)
    copy(HttpHeaderNames.ACCEPT_LANGUAGE)

    new RequestBuilder(actualRequest.getName + PreflightSuffix, HttpMethod.OPTIONS, actualRequest.getUri, actualRequest.getNameResolver)
      .setHeaders(headers)
      .setAutoOrigin(false)
      .setLocalAddresses(actualRequest.getLocalAddresses)
      .setRequestTimeout(actualRequest.getRequestTimeout)
      .setProxyServer(actualRequest.getProxyServer)
      .setProxyProtocolSourceIpV4Address(actualRequest.getProxyProtocolSourceIpV4Address)
      .setProxyProtocolSourceIpV6Address(actualRequest.getProxyProtocolSourceIpV6Address)
      .setHttp2Enabled(actualRequest.isHttp2Enabled)
      .setHttp2PriorKnowledge(actualRequest.getHttp2PriorKnowledge)
      .setHttp2FlowControlWindows(actualRequest.getHttp2FlowControlWindows)
      .setDefaultCharset(defaultCharset)
      .build
  }
}
