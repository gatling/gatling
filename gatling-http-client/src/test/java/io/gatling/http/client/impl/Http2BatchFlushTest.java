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

package io.gatling.http.client.impl;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import java.util.List;
import org.junit.jupiter.api.Test;

class Http2BatchFlushTest {

  private static final class FlushCounter extends ChannelOutboundHandlerAdapter {
    int flushes;

    @Override
    public void flush(ChannelHandlerContext ctx) {
      flushes++;
      ctx.flush();
    }
  }

  private static FlushCounter countFlushes(Http2ClientHarness harness) {
    FlushCounter counter = new FlushCounter();
    // first handler: sees every flush reaching the socket
    harness.client.pipeline().addFirst(counter);
    return counter;
  }

  @Test
  void shouldFlushEachRequestWrittenOnItsOwn() throws Exception {
    try (Http2ClientHarness harness = new Http2ClientHarness(100)) {
      FlushCounter counter = countFlushes(harness);

      harness.sendRequest();
      harness.sendRequest();

      assertEquals(2, counter.flushes);
    }
  }

  @Test
  void shouldFlushABatchOnlyOnceAllItsRequestsAreWritten() throws Exception {
    try (Http2ClientHarness harness = new Http2ClientHarness(100)) {
      FlushCounter counter = countFlushes(harness);

      HttpTx tx1 = harness.sendRequestInBatch();
      harness.sendRequestInBatch();
      harness.sendRequestInBatch();
      assertEquals(0, counter.flushes);

      // like DefaultHttpClient#sendHttp2TxsWithChannel
      harness.client.flush();

      assertEquals(1, counter.flushes);
      assertEquals(List.of(3, 5, 7), harness.streamIdsOpenedByClient());
      // consumed: if the tx is retried on its own, it's flushed
      assertFalse(tx1.deferFlush);
    }
  }
}
