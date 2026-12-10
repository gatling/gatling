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

package io.gatling.http.cookie

import java.util.Locale

import io.gatling.http.client.uri.Uri

import io.netty.handler.codec.http.cookie.Cookie

private[cookie] final case class CookieKey(name: String, domain: String, path: String)

private[cookie] final case class StoredCookie(cookie: Cookie, hostOnly: Boolean, persistent: Boolean, creationTime: Long)

private[cookie] object CookieJar {
  val Empty: CookieJar = CookieJar(Map.empty)

  private def requestDomain(requestUri: Uri) = requestUri.getHost.toLowerCase(Locale.ROOT)

  // rfc6265#section-5.2.3
  // Let cookie-domain be the attribute-value without the leading %x2E (".") character.
  private def cookieDomain(cookieDomain: Option[String], requestDomain: String) = cookieDomain match {
    case Some(dom) =>
      ((if (dom.charAt(0) == '.') dom.substring(1) else dom).toLowerCase(Locale.ROOT), false)
    case _ =>
      (requestDomain, true)
  }

  // rfc6265#section-5.2.4
  private def cookiePath(rawCookiePath: Option[String], requestPath: String) =
    rawCookiePath match {
      case Some(path) if path.nonEmpty && path.charAt(0) == '/' => path
      case _                                                    =>
        // rfc6265#section-5.1.4
        Uri.getLastDirectoryPath(requestPath)
    }

  private def hasExpired(c: Cookie): Boolean = {
    val maxAge = c.maxAge
    maxAge != Cookie.UNDEFINED_MAX_AGE && maxAge <= 0
  }

  // rfc6265#section-5.4
  // check "The string is a host name (i.e., not an IP address)" ignored
  private def domainsMatch(cookieDomain: String, requestDomain: String, hostOnly: Boolean) =
    // a host-only cookie is only sent back to the exact host that set it
    requestDomain == cookieDomain || (!hostOnly && {
      // rfc6265#section-5.1.3: requestDomain ends with "." + cookieDomain, without building this String for every cookie of every request
      val dotIndex = requestDomain.length - cookieDomain.length - 1
      dotIndex >= 0 && requestDomain.charAt(dotIndex) == '.' && requestDomain.endsWith(cookieDomain)
    })

  // rfc6265#section-5.1.4
  // RFC 6265 5.4.2: cookies with longer paths first, then, among cookies with paths of the same length, the ones created first
  private def isSentBefore(key: CookieKey, storedCookie: StoredCookie, otherKey: CookieKey, otherStoredCookie: StoredCookie): Boolean =
    if (key.path.length == otherKey.path.length) {
      storedCookie.creationTime < otherStoredCookie.creationTime
    } else {
      key.path.length > otherKey.path.length
    }

  private def pathsMatch(cookiePath: String, requestPath: String) =
    cookiePath == requestPath ||
      (requestPath.startsWith(cookiePath) && (cookiePath.last == '/' || requestPath.charAt(cookiePath.length) == '/'))

  def apply(uri: Uri, cookies: List[Cookie], nowMillis: Long): CookieJar = Empty.add(uri, cookies, nowMillis)

  // 127.d{1,3}.d{1,3}.d{1,3}, without a regex as it's evaluated for every request sent to such a host
  private def isIpv4Loopback(host: String): Boolean =
    host.startsWith("127.") && {
      val length = host.length
      // the group being read, the first one being 127
      var group = 2
      var digits = 0
      var valid = true
      var i = 4
      while (valid && i < length) {
        val c = host.charAt(i)
        if (c >= '0' && c <= '9') {
          digits += 1
          valid = digits <= 3
        } else if (c == '.') {
          // closing a group, that can't be empty
          valid = digits > 0 && group < 4
          group += 1
          digits = 0
        } else {
          valid = false
        }
        i += 1
      }
      valid && group == 4 && digits > 0
    }

  private def isLocalhost(host: String): Boolean =
    host != null &&
      (
        host == "localhost" || host == "localhost." ||
          host.endsWith(".localhost") || host.endsWith(".localhost.") ||
          // The host matches a CIDR notation of ::1/128
          host == "[::1]" || host == "[0000:0000:0000:0000:0000:0000:0000:0001]" ||
          // The host matches a CIDR notation of 127.0.0.0/8
          isIpv4Loopback(host)
      )

  private def isSecureContext(uri: Uri): Boolean =
    uri.getScheme == Uri.HTTPS ||
      uri.getScheme == Uri.WSS ||
      isLocalhost(uri.getHost)
}

private[http] final case class CookieJar(store: Map[CookieKey, StoredCookie]) {
  import CookieJar._

  /**
   * @param requestUri
   *   the uri used to deduce defaults for optional domains and paths
   * @param cookies
   *   the cookies to store
   */
  def add(requestUri: Uri, cookies: List[Cookie], nowMillis: Long): CookieJar =
    add(requestDomain(requestUri), requestUri.getNonEmptyPath, isSecureContext(requestUri), cookies, nowMillis)

  /**
   * Used for cookies added by the user with the DSL: there's no origin, so the secure origin rules don't apply.
   */
  def add(requestDomain: String, requestPath: String, cookies: List[Cookie], nowMillis: Long): CookieJar =
    add(requestDomain, requestPath, secureContext = true, cookies, nowMillis)

  private def add(requestDomain: String, requestPath: String, secureContext: Boolean, cookies: List[Cookie], nowMillis: Long): CookieJar = {
    val newStore = cookies.foldLeft(store) { (updatedStore, cookie) =>
      val (keyDomain, hostOnly) = cookieDomain(Option(cookie.domain), requestDomain)

      val keyPath = cookiePath(Option(cookie.path), requestPath)

      val key = CookieKey(cookie.name, keyDomain, keyPath)

      if (!secureContext && (cookie.isSecure || shadowsSecureCookie(updatedStore, key))) {
        // draft-ietf-httpbis-rfc6265bis#section-5.7
        // a non-secure origin can't set a Secure cookie, nor overwrite, delete or shadow an existing one
        updatedStore
      } else if (hasExpired(cookie)) {
        updatedStore - key
      } else {
        val persistent = cookie.maxAge != Cookie.UNDEFINED_MAX_AGE
        // rfc6265#section-5.3 step 11.3: a cookie that replaces an existing one keeps its creation time, hence its position in the Cookie header
        val creationTime = updatedStore.get(key) match {
          case Some(oldCookie) => oldCookie.creationTime
          case _               => nowMillis
        }
        updatedStore + (key -> StoredCookie(cookie, hostOnly, persistent, creationTime))
      }
    }

    CookieJar(newStore)
  }

  // draft-ietf-httpbis-rfc6265bis#section-5.7
  // an existing Secure cookie with the same name, whose domain domain-matches the new cookie's (or vice-versa),
  // and whose path is path-matched by the new cookie's path
  private def shadowsSecureCookie(store: Map[CookieKey, StoredCookie], key: CookieKey): Boolean =
    store.exists { case (storedKey, storedCookie) =>
      storedCookie.cookie.isSecure &&
      storedKey.name == key.name &&
      (domainsMatch(storedKey.domain, key.domain, hostOnly = false) || domainsMatch(key.domain, storedKey.domain, hostOnly = false)) &&
      pathsMatch(storedKey.path, key.path)
    }

  // used by getCookieValue
  def find(name: String, requestDomain: String, requestPath: Option[String], requestSecure: Option[Boolean]): List[Cookie] =
    if (store.isEmpty) {
      Nil
    } else {
      store.collect {
        case (key, storedCookie)
            if key.name == name &&
              domainsMatch(key.domain, requestDomain, storedCookie.hostOnly) &&
              requestPath.forall(pathsMatch(key.path, _))
              && requestSecure.forall(_ == storedCookie.cookie.isSecure) =>
          storedCookie.cookie
      }.toList
    }

  // used by getStoredCookies, for HTTP requests
  def get(requestUri: Uri): List[Cookie] =
    if (store.isEmpty) {
      Nil
    } else {
      val domain = requestDomain(requestUri)
      val path = requestUri.getNonEmptyPath
      val secureContext = isSecureContext(requestUri)

      // on the hot path of every request: single pass, without building an intermediate Map nor a tuple per matching cookie
      val matchingKeys = new Array[CookieKey](store.size)
      val matchingCookies = new Array[StoredCookie](store.size)
      var matchingCount = 0
      store.foreachEntry { (key, storedCookie) =>
        if (
          domainsMatch(key.domain, domain, storedCookie.hostOnly) &&
          pathsMatch(key.path, path) &&
          (secureContext || !storedCookie.cookie.isSecure)
        ) {
          // stable insertion sort, there's only a handful of cookies: longest paths first, then oldest first
          var i = matchingCount
          while (i > 0 && isSentBefore(key, storedCookie, matchingKeys(i - 1), matchingCookies(i - 1))) {
            matchingKeys(i) = matchingKeys(i - 1)
            matchingCookies(i) = matchingCookies(i - 1)
            i -= 1
          }
          matchingKeys(i) = key
          matchingCookies(i) = storedCookie
          matchingCount += 1
        }
      }

      var cookies: List[Cookie] = Nil
      var j = matchingCount - 1
      while (j >= 0) {
        cookies = matchingCookies(j).cookie :: cookies
        j -= 1
      }
      cookies
    }

}
