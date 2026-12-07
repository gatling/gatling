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

package io.gatling.http

import java.net.InetSocketAddress
import java.util.concurrent.{ ConcurrentLinkedQueue, TimeUnit }
import java.util.concurrent.atomic.{ AtomicBoolean, AtomicInteger }

import scala.jdk.CollectionConverters._

import com.typesafe.scalalogging.LazyLogging
import io.netty.bootstrap.ServerBootstrap
import io.netty.channel._
import io.netty.channel.ChannelHandler.Sharable
import io.netty.channel.nio.NioIoHandler
import io.netty.channel.socket.nio.NioServerSocketChannel
import io.netty.handler.codec.http._
import io.netty.handler.logging.{ LogLevel, LoggingHandler }
import io.netty.util.ReferenceCountUtil
import io.netty.util.internal.logging.{ InternalLoggerFactory, Slf4JLoggerFactory }

@Sharable
private[http] class ServerHandler(
    requestHandler: PartialFunction[FullHttpRequest, ChannelHandlerContext => Unit],
    requests: ConcurrentLinkedQueue[FullHttpRequest]
) extends ChannelInboundHandlerAdapter
    with LazyLogging {
  override def channelRead(ctx: ChannelHandlerContext, msg: AnyRef): Unit =
    msg match {
      case request: FullHttpRequest =>
        requests.add(request)
        requestHandler.lift(request) match {
          case Some(definedRequestHandler) =>
            definedRequestHandler(ctx)
          case _ =>
            logger.error(s"Unhandled request $request")
            ctx
              .writeAndFlush(new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.NOT_FOUND))
              .addListener(ChannelFutureListener.CLOSE)
        }

      case errorMsg =>
        logger.error(s"Unknown message $errorMsg")
        ReferenceCountUtil.release(errorMsg)
    }
}

/**
 * Responds to requests with a 100-continue expectation with a 417 without reading their body, like when an HTTP/1.0 hop is involved.
 */
private[http] final class ExpectationRejecter(rejectedExpectations: AtomicInteger) extends ChannelInboundHandlerAdapter {
  private val droppingBody = new AtomicBoolean

  override def channelRead(ctx: ChannelHandlerContext, msg: AnyRef): Unit =
    msg match {
      case request: HttpRequest if HttpUtil.is100ContinueExpected(request) =>
        rejectedExpectations.incrementAndGet()
        // HttpServerCodec always follows with content, ending with a LastHttpContent
        droppingBody.set(true)
        ReferenceCountUtil.release(request)
        val response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.EXPECTATION_FAILED)
        response.headers.setInt(HttpHeaderNames.CONTENT_LENGTH, 0)
        ctx.writeAndFlush(response)

      case content: LastHttpContent if droppingBody.get =>
        droppingBody.set(false)
        ReferenceCountUtil.release(content)

      case content: HttpContent if droppingBody.get =>
        ReferenceCountUtil.release(content)

      case _ => ctx.fireChannelRead(msg)
    }
}

@SuppressWarnings(Array("org.wartremover.warts.PartialFunctionApply"))
private[http] class HttpServer(
    requestHandler: PartialFunction[FullHttpRequest, ChannelHandlerContext => Unit],
    port: Int,
    rejectExpectations: Boolean
) extends LazyLogging {
  val requests = new ConcurrentLinkedQueue[FullHttpRequest]
  val rejectedExpectations = new AtomicInteger

  InternalLoggerFactory.setDefaultFactory(Slf4JLoggerFactory.INSTANCE)

  val serverHandler = new ServerHandler(requestHandler, requests)
  val bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory)
  val workerGroup = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory)

  val serverBootstrap = new ServerBootstrap()
    .group(bossGroup, workerGroup)
    .channel(classOf[NioServerSocketChannel])
    .handler(new LoggingHandler(LogLevel.DEBUG))
    .childHandler(new ChannelInitializer[Channel] {
      override def initChannel(ch: Channel): Unit = {
        ch.pipeline.addLast("httpDecoder", new HttpServerCodec)
        if (rejectExpectations) {
          // otherwise, HttpObjectAggregator responds with 100 Continue
          ch.pipeline.addLast("expectationRejecter", new ExpectationRejecter(rejectedExpectations))
        }
        ch.pipeline
          .addLast("chunkAggregator", new HttpObjectAggregator(Int.MaxValue))
          .addLast("compressor", new HttpContentCompressor)
          .addLast("serverHandler", serverHandler)
      }
    })

  val ch = serverBootstrap.bind(new InetSocketAddress(port)).sync.channel

  def stop(): Unit = {
    // close the listening socket synchronously, otherwise the next test can fail to bind the same port
    ch.close.sync
    requests.asScala.foreach(ReferenceCountUtil.release)
    bossGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS)
    workerGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS)
  }
}
