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

/**
 * The credentials mode of fetch requests (https://fetch.spec.whatwg.org/#concept-request-credentials-mode): whether cookies and HTTP authentication are sent
 * with a request, and whether the cookies of its response are stored. Only applies when CORS is enabled on the protocol.
 */
sealed abstract class Credentials extends Product with Serializable

object Credentials {

  /** Never send nor store credentials, like `fetch(url, {credentials: 'omit'})` */
  case object Omit extends Credentials

  /** Only send and store credentials for same-origin requests, the fetch default */
  case object SameOrigin extends Credentials

  /** Always send and store credentials, like `fetch(url, {credentials: 'include'})` or `XMLHttpRequest.withCredentials = true` */
  case object Include extends Credentials
}
