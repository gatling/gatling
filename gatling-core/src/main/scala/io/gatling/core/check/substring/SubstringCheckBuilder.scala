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

package io.gatling.core.check.substring

import io.gatling.core.check.{ CheckBuilder, Extractor }
import io.gatling.core.session.Expression

sealed trait SubstringCheckType

final class SubstringCheckBuilder(pattern: Expression[String])
    extends CheckBuilder.MultipleFind.Default[SubstringCheckType, String, Int](logActualValueInError = true) {
  override protected def findExtractor(occurrence: Int): Expression[Extractor[String, Int]] = pattern.mapStatic(SubstringExtractors.find(_, occurrence))
  override protected def findAllExtractor: Expression[Extractor[String, Seq[Int]]] = pattern.mapStatic(SubstringExtractors.findAll)
  override protected def countExtractor: Expression[Extractor[String, Int]] = pattern.mapStatic(SubstringExtractors.count)
}
