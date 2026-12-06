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

package io.gatling.javaapi.http;

/**
 * The credentials mode of fetch requests: whether cookies and HTTP authentication are sent with a
 * request, and whether the cookies of its response are stored. Only applies when CORS is enabled on
 * the protocol.
 */
public enum Credentials {
  /** Never send nor store credentials, like {@code fetch(url, {credentials: 'omit'})} */
  OMIT(io.gatling.http.cors.Credentials.Omit$.MODULE$),
  /** Only send and store credentials for same-origin requests, the fetch default */
  SAME_ORIGIN(io.gatling.http.cors.Credentials.SameOrigin$.MODULE$),
  /**
   * Always send and store credentials, like {@code fetch(url, {credentials: 'include'})} or {@code
   * XMLHttpRequest.withCredentials = true}
   */
  INCLUDE(io.gatling.http.cors.Credentials.Include$.MODULE$);

  private final io.gatling.http.cors.Credentials scalaCredentials;

  Credentials(io.gatling.http.cors.Credentials scalaCredentials) {
    this.scalaCredentials = scalaCredentials;
  }

  io.gatling.http.cors.Credentials asScala() {
    return scalaCredentials;
  }
}
