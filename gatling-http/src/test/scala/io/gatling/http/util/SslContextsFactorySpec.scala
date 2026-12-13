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

package io.gatling.http.util

import io.gatling.core.config.GatlingConfiguration

import io.netty.buffer.ByteBufAllocator
import io.netty.handler.ssl.{ IdentityCipherSuiteFilter, OpenSsl, ReferenceCountedOpenSslEngine, SslContext, SslContextBuilder, SslProvider }
import io.netty.util.ReferenceCountUtil
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class SslContextsFactorySpec extends AnyFlatSpecLike with Matchers {
  private val sslConfig = GatlingConfiguration.loadForTest().ssl

  private def enabledCipherSuites(sslContext: SslContext): Seq[String] =
    try {
      val engine = sslContext.newEngine(ByteBufAllocator.DEFAULT).asInstanceOf[ReferenceCountedOpenSslEngine]
      try {
        engine.getEnabledCipherSuites.toSeq
      } finally {
        engine.release()
      }
    } finally {
      ReferenceCountUtil.release(sslContext)
    }

  "SslContextsFactory" should "not pass the SSL_ aliases of the OpenSSL cipher suites" in {
    sslConfig.useOpenSsl shouldBe true
    OpenSsl.isAvailable shouldBe true

    SslContextsFactory.OpenSslSupportedCipherSuites.size should be < OpenSsl.availableJavaCipherSuites.size
    all(SslContextsFactory.OpenSslSupportedCipherSuites) should not startWith "SSL_"
  }

  it should "enable the same OpenSSL cipher suites, in the same order, as all the supported ones" in {
    val allSupported = SslContextBuilder.forClient
      .sslProvider(SslProvider.OPENSSL_REFCNT)
      .ciphers(null, IdentityCipherSuiteFilter.INSTANCE_DEFAULTING_TO_SUPPORTED_CIPHERS)
      .build

    val sslContexts = new SslContextsFactory(sslConfig, enableHostnameVerification = false).newSslContexts(http2Enabled = false, None)
    val actual =
      try {
        enabledCipherSuites(ReferenceCountUtil.retain(sslContexts.getSslContext))
      } finally {
        sslContexts.close()
      }

    actual shouldBe enabledCipherSuites(allSupported)
  }
}
