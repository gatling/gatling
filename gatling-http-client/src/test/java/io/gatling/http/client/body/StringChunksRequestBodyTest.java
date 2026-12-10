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

package io.gatling.http.client.body;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.gatling.http.client.body.stringchunks.StringChunksRequestBody;
import io.gatling.netty.util.StringWithCachedBytes;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.CompositeByteBuf;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StringChunksRequestBodyTest {

  private static List<StringWithCachedBytes> chunks(String... strings) {
    List<StringWithCachedBytes> chunks = new ArrayList<>();
    for (String string : strings) {
      chunks.add(new StringWithCachedBytes(string, UTF_8));
    }
    return chunks;
  }

  private static void assertContent(
      String expected, boolean expectedComposite, List<StringWithCachedBytes> chunks) {
    StringChunksRequestBody body = new StringChunksRequestBody(chunks, UTF_8);
    WritableContent writableContent = body.build(ByteBufAllocator.DEFAULT);
    ByteBuf bb = (ByteBuf) writableContent.getContent();
    try {
      byte[] expectedBytes = expected.getBytes(UTF_8);
      assertEquals(expectedBytes.length, writableContent.getContentLength());
      assertEquals(expectedBytes.length, bb.readableBytes());
      assertEquals(expected, bb.toString(UTF_8));
      assertEquals(expectedComposite, bb instanceof CompositeByteBuf);
      assertEquals(expected, new String(body.getBytes(), UTF_8));
    } finally {
      bb.release();
    }
  }

  @Test
  void shouldWriteSmallChunkedBodiesIntoASingleBuffer() {
    assertContent(
        "{\"id\":42,\"name\":\"héllo\"}",
        false,
        chunks("{\"id\":", "42", ",\"name\":\"", "héllo", "\"}"));
  }

  @Test
  void shouldNotCopyLargeChunkedBodies() {
    String large = "é".repeat(8 * 1024);
    assertContent("{\"id\":" + large + "}", true, chunks("{\"id\":", large, "}"));
  }

  @Test
  void shouldWrapASingleChunk() {
    List<StringWithCachedBytes> chunks = chunks("single");
    assertContent("single", false, chunks);
    ByteBuf bb =
        (ByteBuf)
            new StringChunksRequestBody(chunks, UTF_8).build(ByteBufAllocator.DEFAULT).getContent();
    try {
      // no copy
      assertTrue(bb.hasArray());
      assertFalse(bb.isDirect());
    } finally {
      bb.release();
    }
  }

  @Test
  void shouldSupportEmptyBodies() {
    assertContent("", false, chunks());
  }
}
