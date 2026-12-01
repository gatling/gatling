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

package io.gatling.core.feeder

/**
 * A pseudo-random permutation of [0, size), drawn from a key, that can be walked without allocating it, so that each virtual user of a perUser shuffle feeder
 * gets its own random order of the records for the price of one single Long in its Session.
 *
 * It's a 4 rounds balanced Feistel network over the smallest even power of 2 that covers the size. Values that fall out of [0, size) are encrypted again until
 * they fall back in, which terminates as the cycle of an in range value goes through this very value. As the domain is less than 4 times the size, it takes
 * less than 4 passes on average.
 *
 * This is not a cryptographic permutation, we only want each virtual user to get a different order.
 */
private[gatling] final class RandomPermutation(size: Int) {
  require(size > 0, s"Can't permute an empty range, size was $size")

  private val halfBits: Int = {
    val bits = math.max(2, 32 - Integer.numberOfLeadingZeros(size - 1))
    (bits + 1) / 2
  }
  private val halfMask: Long = (1L << halfBits) - 1

  private def mix(value: Long): Long = {
    // SplitMix64 finalizer
    var z = value
    z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L
    z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL
    z ^ (z >>> 31)
  }

  private def encrypt(value: Long, key: Long): Long = {
    var left = value >>> halfBits
    var right = value & halfMask
    var round = 1
    while (round <= 4) {
      val newRight = left ^ (mix(key ^ (right + round * 0x9e3779b97f4a7c15L)) & halfMask)
      left = right
      right = newRight
      round += 1
    }
    (left << halfBits) | right
  }

  /**
   * @param index
   *   the rank in the permutation, in [0, size)
   * @param key
   *   the key the permutation is drawn from
   * @return
   *   the value at this rank, in [0, size)
   */
  def apply(index: Int, key: Long): Int = {
    var value = encrypt(index.toLong, key)
    while (value >= size) {
      value = encrypt(value, key)
    }
    value.toInt
  }
}
