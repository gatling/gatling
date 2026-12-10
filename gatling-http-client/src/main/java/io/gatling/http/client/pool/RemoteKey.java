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

package io.gatling.http.client.pool;

import io.gatling.http.client.proxy.ProxyServer;
import io.gatling.http.client.uri.Uri;
import java.util.Objects;

public final class RemoteKey {

  // on the hot path of every request: don't build the target's base url, compare its components
  public static RemoteKey newKey(Uri uri, ProxyServer proxyServer) {
    if (proxyServer == null) {
      return new RemoteKey(
          uri.getScheme(), uri.getUserInfo(), uri.getHost(), uri.getExplicitPort(), null, 0);
    } else {
      return new RemoteKey(
          uri.getScheme(),
          uri.getUserInfo(),
          uri.getHost(),
          uri.getExplicitPort(),
          proxyServer.getHost(),
          proxyServer.getPort());
    }
  }

  private final String targetScheme;
  private final String targetUserInfo;
  private final String targetHost;
  // explicit, so that the scheme's default port and no port are the same remote
  private final int targetPort;
  private final String proxyHost;
  private final int proxyPort;

  private RemoteKey(
      String targetScheme,
      String targetUserInfo,
      String targetHost,
      int targetPort,
      String proxyHost,
      int proxyPort) {
    this.targetScheme = targetScheme;
    this.targetUserInfo = targetUserInfo;
    this.targetHost = targetHost;
    this.targetPort = targetPort;
    this.proxyHost = proxyHost;
    this.proxyPort = proxyPort;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;

    RemoteKey that = (RemoteKey) o;

    return targetPort == that.targetPort
        && proxyPort == that.proxyPort
        && targetHost.equals(that.targetHost)
        && targetScheme.equals(that.targetScheme)
        && Objects.equals(targetUserInfo, that.targetUserInfo)
        && Objects.equals(proxyHost, that.proxyHost);
  }

  @Override
  public int hashCode() {
    int result = targetHost.hashCode();
    result = 31 * result + targetScheme.hashCode();
    result = 31 * result + targetPort;
    result = 31 * result + (targetUserInfo != null ? targetUserInfo.hashCode() : 0);
    result = 31 * result + (proxyHost != null ? proxyHost.hashCode() : 0);
    result = 31 * result + proxyPort;
    return result;
  }

  @Override
  public String toString() {
    return "RemoteKey{"
        + "targetScheme='"
        + targetScheme
        + '\''
        + ", targetUserInfo='"
        + targetUserInfo
        + '\''
        + ", targetHost='"
        + targetHost
        + '\''
        + ", targetPort="
        + targetPort
        + ", proxyHost='"
        + proxyHost
        + '\''
        + ", proxyPort="
        + proxyPort
        + '}';
  }
}
