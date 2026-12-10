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

package io.gatling.http.action.sse.fsm

import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

import scala.jdk.CollectionConverters._
import scala.util.control.NonFatal

import io.gatling.commons.util.Clock
import io.gatling.commons.util.Throwables._
import io.gatling.core.session.Session
import io.gatling.core.stats.StatsEngine
import io.gatling.http.action.sse.SseListener
import io.gatling.http.client.Request
import io.gatling.http.client.impl.PrematureCloseException
import io.gatling.http.client.uri.Uri
import io.gatling.http.client.util.HttpUtils
import io.gatling.http.cookie.CookieSupport
import io.gatling.http.engine.HttpEngine
import io.gatling.http.engine.response.FollowUpProcessor
import io.gatling.http.protocol.HttpProtocol
import io.gatling.http.util.{ HttpHelper, SslContexts }

import com.typesafe.scalalogging.StrictLogging
import io.netty.handler.codec.http.{ HttpHeaderNames, HttpHeaders, HttpResponseStatus }
import io.netty.handler.codec.http.cookie.Cookie
import io.netty.util.AsciiString

/**
 * Cookies received while connecting, to be stored in the virtual user's session once connected
 */
final case class SseResponseCookies(uri: Uri, cookies: List[Cookie], timestamp: Long)

sealed trait SseStreamState
object SseStreamState {
  final case class Connecting(listener: SseListener) extends SseStreamState
  final case class Connected(listener: SseListener) extends SseStreamState
  final case class Closing(listener: SseListener) extends SseStreamState
  case object Closed extends SseStreamState
}

final class SseTooManyRedirectsException(maxRedirects: Int) extends IOException(s"Too many redirects, max is $maxRedirects") {
  override def fillInStackTrace(): Throwable = this
}

final class SseMissingLocationException extends IOException("Redirect status, yet no Location header") {
  override def fillInStackTrace(): Throwable = this
}

object SseStream {
  private val LastEventIdHeaderName = new AsciiString("Last-Event-ID")
  private val DefaultRetryDelayInMillis = 3000
}

final class SseStream(
    originalSession: Session,
    initialConnectRequest: Request,
    connectActionName: String,
    // null when the virtual user uses the default ones
    userSslContexts: SslContexts,
    httpProtocol: HttpProtocol,
    defaultCharset: Charset,
    httpEngine: HttpEngine,
    statsEngine: StatsEngine,
    clock: Clock
) extends StrictLogging {
  private val groups = originalSession.groups
  private[fsm] var fsm: SseFsm = _
  private var state: SseStreamState = _
  private var lastEventId: Option[String] = None
  private var retryDelayInMillis = SseStream.DefaultRetryDelayInMillis
  // like Chrome and the WHATWG spec (which refetch the same request, whose URL is updated by its redirects),
  // reconnections target the URL the last connection was redirected to, whatever the redirect status.
  // Permanent redirects are not stored in the HTTP cache (PermanentRedirectCacheSupport): reconnections already skip them.
  private var connectRequest = initialConnectRequest
  // the session the stream was opened with, plus every cookie the stream received since (redirects and responses, reconnections included),
  // so that, like Chrome with its cookie jar, reconnections send them, eg a load balancer's sticky session cookie
  private var cookieSession = originalSession
  // state of the current connection attempt's redirect chain
  private var redirectCount = 0
  private var redirectCookies: List[SseResponseCookies] = Nil

  def followRedirect: Boolean = httpProtocol.responsePart.followRedirect

  def connect(): Unit = {
    logger.debug("(re-)connecting stream")
    redirectCount = 0
    redirectCookies = Nil

    // the Cookie header the user set is merged with the stored cookies, not overridden
    val cookieHeader =
      HttpUtils.mergeCookieHeader(connectRequest.getUserCookieHeader, CookieSupport.getStoredCookies(cookieSession, connectRequest.getUri).asJava)
    if (cookieHeader != null) {
      connectRequest.getHeaders.set(HttpHeaderNames.COOKIE, cookieHeader)
    }

    lastEventId.foreach { lastEventId =>
      connectRequest.getHeaders.set(SseStream.LastEventIdHeaderName, lastEventId)
    }

    // [e]
    //
    // [e]
    sendConnectRequest()
  }

  private def sendConnectRequest(): Unit = {
    val listener = new SseListener(this)
    state = SseStreamState.Connecting(listener)
    httpEngine.executeRequest(
      connectRequest,
      originalSession.userId,
      httpProtocol.enginePart.shareConnections,
      originalSession.eventLoop,
      listener,
      userSslContexts
    )
  }

  def redirected(status: HttpResponseStatus, headers: HttpHeaders): Unit =
    state match {
      case SseStreamState.Connecting(_) =>
        val location = headers.get(HttpHeaderNames.LOCATION)
        if (redirectCount >= httpProtocol.responsePart.maxRedirects) {
          crash(new SseTooManyRedirectsException(httpProtocol.responsePart.maxRedirects))
        } else if (location == null) {
          crash(new SseMissingLocationException)
        } else {
          // the listener is already closed and would swallow any exception, eg a malformed Location, so we must crash ourselves
          try {
            val currentUri = connectRequest.getUri
            val redirectUri = HttpHelper.resolveFromUri(currentUri, location)
            logger.debug(s"Stream redirected with status ${status.code} to $redirectUri")
            val cookies = HttpHelper.responseCookies(headers)
            if (cookies.nonEmpty) {
              val now = clock.nowMillis
              cookieSession = CookieSupport.storeCookies(cookieSession, currentUri, cookies, now)
              redirectCookies = SseResponseCookies(currentUri, cookies, now) :: redirectCookies
            }
            redirectCount += 1
            connectRequest = FollowUpProcessor.redirectRequest(
              initialConnectRequest.getName,
              connectRequest,
              cookieSession,
              status,
              headers,
              httpProtocol,
              redirectUri,
              defaultCharset,
              redirectCount,
              None
            )
            sendConnectRequest()
          } catch {
            case NonFatal(e) => crash(e)
          }
        }

      case SseStreamState.Closing(_) =>
        logger.debug("Stream redirected while state was Closing. Closing.")
        state = SseStreamState.Closed

      case SseStreamState.Connected(listener) =>
        illegalState(listener, "Invalid state: stream was redirected while state was Connected. Please report.")

      case SseStreamState.Closed =>
        illegalState(null, "Invalid state: stream was redirected while state was Closed. Please report.")
    }

  def connected(cookies: List[Cookie]): Unit =
    state match {
      case SseStreamState.Connecting(listener) =>
        logger.debug("Stream connected while in state Connecting. Processing.")
        state = SseStreamState.Connected(listener)
        val allCookies =
          if (cookies.isEmpty) {
            redirectCookies.reverse
          } else {
            val responseCookies = SseResponseCookies(connectRequest.getUri, cookies, clock.nowMillis)
            cookieSession = CookieSupport.storeCookies(cookieSession, responseCookies.uri, responseCookies.cookies, responseCookies.timestamp)
            (responseCookies :: redirectCookies).reverse
          }
        fsm.onSseStreamConnected(allCookies)

      case SseStreamState.Connected(listener) =>
        illegalState(listener, "Invalid state: stream was connected while state was Connected. Please report.")

      case SseStreamState.Closing(listener) =>
        logger.debug("Stream connected while state was Closing. Closing.")
        listener.closeChannel()
        fsm.onSseStreamClosed()
        state = SseStreamState.Closed

      case SseStreamState.Closed =>
        illegalState(null, "Invalid state: stream was connected while state was Closed. Please report.")
    }

  def endOfStream(): Unit =
    state match {
      case SseStreamState.Connecting(listener) =>
        illegalState(listener, "Invalid state: server ended the stream while state was Connecting. Please report.")

      case SseStreamState.Connected(_) =>
        logger.debug("End of stream reached while in state Connected.")
        state = SseStreamState.Closed
        fsm.onSseEndOfStream()

      case SseStreamState.Closing(_) =>
        state = SseStreamState.Closed // so everything gets garbage collected

      case SseStreamState.Closed => // already closed, do nothing
        logger.debug("End of stream reached while in state Closed.")
    }

  def closeFromClient(): Unit =
    state match {
      case SseStreamState.Connecting(listener) =>
        listener.closeChannel()
        state = SseStreamState.Closing(listener)
        fsm.onSseStreamClosed()

      case SseStreamState.Connected(listener) =>
        listener.closeChannel()
        state = SseStreamState.Closing(listener)
        fsm.onSseStreamClosed()

      case SseStreamState.Closing(listener) =>
        illegalState(listener, "Invalid state: client closed the stream while state was Closing. Please report.")

      case SseStreamState.Closed => // already closed, do nothing
    }

  def crash(throwable: Throwable): Unit = {
    if (logger.underlying.isDebugEnabled) {
      logger.debug("Sse stream crashed", throwable)
    } else {
      val errorMessage = throwable.rootMessage
      logger.error(s"Sse stream crashed: $errorMessage")
    }

    state match {
      case SseStreamState.Connecting(_) =>
        state = SseStreamState.Closed
        fsm.onSseStreamCrashed(throwable)

      case SseStreamState.Connected(_) =>
        if (throwable == PrematureCloseException.INSTANCE) {
          // reconnect
          originalSession.eventLoop.schedule(
            (() => connect()): Runnable,
            retryDelayInMillis,
            TimeUnit.MILLISECONDS
          )
        } else {
          state = SseStreamState.Closed
          fsm.onSseStreamCrashed(throwable)
        }

      case SseStreamState.Closing(_) =>
        state = SseStreamState.Closed

      case SseStreamState.Closed =>
      // weird but ignore
    }
  }

  def eventReceived(event: ServerSentEvent): Unit = {
    if (event.id.isDefined) {
      lastEventId = event.id
    }
    event.retry.foreach(retryDelayInMillis = _)

    state match {
      case SseStreamState.Connected(_) =>
        logger.debug(s"Received SSE event $event while in Open state. Propagating.")
        fsm.onSseReceived(event)
      case SseStreamState.Connecting(listener) =>
        illegalState(listener, s"Invalid state: received SSE $event while state was Connecting. Please report.")
      case SseStreamState.Closing(_) =>
        logger.debug(s"Received SSE event $event while in ProcessingClientCloseRequest state. Ignoring.")
      case _ =>
        illegalState(null, s"Invalid state: received SSE $event while state was Close. Please report.")
    }
  }

  private def illegalState(listener: SseListener, message: String): Unit = {
    fsm.onSseStreamCrashed(new IllegalStateException(message))
    if (listener != null) {
      listener.closeChannel()
    }
    state = SseStreamState.Closed
  }
}
