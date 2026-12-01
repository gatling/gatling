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

import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

class RandomPermutationSpec extends AnyFlatSpecLike with Matchers {
  "RandomPermutation" should "be a permutation of [0, size), whatever the size and the key" in {
    for {
      size <- (1 to 70) ++ Seq(127, 128, 129, 1000, 1023, 1024, 1025)
      key <- Seq(0L, 1L, -1L, 42L, Long.MaxValue, Long.MinValue)
    } {
      val permutation = new RandomPermutation(size)
      val values = (0 until size).map(permutation(_, key))
      values.sorted shouldBe (0 until size)
    }
  }

  it should "give different orders for different keys" in {
    val size = 1000
    val permutation = new RandomPermutation(size)
    val orders = (1L to 10L).map(key => (0 until size).map(permutation(_, key)))
    orders.distinct.size shouldBe orders.size
    orders.foreach(_ should not be (0 until size))
  }

  it should "reject an empty range" in {
    an[IllegalArgumentException] should be thrownBy new RandomPermutation(0)
  }
}
