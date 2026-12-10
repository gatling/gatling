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

package io.gatling.core.stats.writer

import java.io.{ DataInputStream, RandomAccessFile }
import java.nio.ByteBuffer
import java.nio.file.Files

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

// lives in gatling-charts because StringInternals requires --add-opens=java.base/java.lang=ALL-UNNAMED, that only this module's tests are run with
class BufferedFileChannelWriterSpec extends AnyFlatSpecLike with Matchers {
  private val BufferSize = 16

  private def readString(is: DataInputStream): String = {
    val length = is.readInt()
    if (length == 0) {
      ""
    } else {
      val value = is.readNBytes(length)
      StringInternals.newString(value, is.readByte())
    }
  }

  private def write(f: BufferedFileChannelWriter => Unit)(read: DataInputStream => Unit): Unit = {
    val file = Files.createTempFile("gatling-", ".log")
    try {
      val writer = new BufferedFileChannelWriter(new RandomAccessFile(file.toFile, "rw").getChannel, ByteBuffer.allocate(BufferSize))
      try {
        f(writer)
      } finally {
        writer.close()
      }
      val is = new DataInputStream(Files.newInputStream(file))
      try {
        read(is)
        is.read() shouldBe -1
      } finally {
        is.close()
      }
    } finally {
      Files.delete(file)
    }
  }

  "writeString" should "flush when an empty String doesn't fit in the remaining space" in {
    write { writer =>
      // leaves less than an Int
      (0 until BufferSize - 2).foreach(_ => writer.writeByte(1))
      writer.writeString("")
      writer.writeString("a")
    } { is =>
      is.readNBytes(BufferSize - 2).length shouldBe BufferSize - 2
      readString(is) shouldBe ""
      readString(is) shouldBe "a"
    }
  }

  it should "write Strings that are larger than the buffer" in {
    val large = "a" * (BufferSize * 10)
    val largeNonLatin = "\u20ac" * (BufferSize * 10)
    write { writer =>
      writer.writeInt(1)
      writer.writeString(large)
      writer.writeString(largeNonLatin)
      writer.writeString("b")
    } { is =>
      is.readInt() shouldBe 1
      readString(is) shouldBe large
      readString(is) shouldBe largeNonLatin
      readString(is) shouldBe "b"
    }
  }

  "writeCachedString" should "write an empty String on a buffer boundary" in {
    write { writer =>
      // room for the cache index, but not for the String's length
      (0 until BufferSize - 6).foreach(_ => writer.writeByte(1))
      writer.writeCachedString("")
      writer.writeCachedString("")
    } { is =>
      is.readNBytes(BufferSize - 6).length shouldBe BufferSize - 6
      is.readInt() shouldBe 1
      readString(is) shouldBe ""
      is.readInt() shouldBe -1
    }
  }
}
