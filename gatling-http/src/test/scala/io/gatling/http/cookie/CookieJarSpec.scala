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

import io.gatling.http.client.uri.Uri

import io.netty.handler.codec.http.cookie.ClientCookieDecoder.LAX.decode
import io.netty.handler.codec.http.cookie.ClientCookieEncoder.LAX.encode
import org.scalatest.flatspec.AnyFlatSpecLike
import org.scalatest.matchers.should.Matchers

@SuppressWarnings(Array("org.wartremover.warts.SeqApply"))
class CookieJarSpec extends AnyFlatSpecLike with Matchers {
  "storeCookies" should "return nothing when it's empty" in {
    new CookieJar(Map.empty).get(Uri.create("http://docs.foo.com")) shouldBe empty
  }

  it should "support adding cookie with empty path" in {
    val cookie = decode("ALPHA=VALUE1; path=")
    val uri = Uri.create("http://www.foo.com")
    CookieJar.Empty.add(uri, List(cookie), System.currentTimeMillis()).get(uri) should not be empty
  }

  it should "not return cookie when it was set on another domain" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.bar.com")) shouldBe empty
  }

  it should "return the cookie when it was set on the same path" in {
    val cookie = decode("ALPHA=VALUE1; path=/bar/")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/bar/")) should have size 1
  }

  it should "return the cookie when it was set on a parent path" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/bar/baz")) should have size 1
  }

  it should "not return the cookie when domain matches but path is different" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com/bar"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/baz")) shouldBe empty
  }

  it should "not return the cookie when domain matches but path is a parent" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com/bar"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com")) shouldBe empty
  }

  it should "return the cookie when domain matches and path is a child" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com/bar"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/bar/baz")) should have size 1
  }

  it should "return cookie when it was set on a sub domain" in {
    val cookie = decode("ALPHA=VALUE1; Domain=.foo.com")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://bar.foo.com")) should have size 1
  }

  it should "replace cookie when set on the same domain and path" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val uri = Uri.create("http://www.foo.com/bar/baz")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    val storedCookies = cookieStore.add(uri, List(decode("ALPHA=VALUE2; Domain=www.foo.com; path=/bar")), System.currentTimeMillis()).get(uri)
    storedCookies should have size 1
    storedCookies.head.value shouldBe "VALUE2"
  }

  it should "not replace cookies when they don't have the same name" in {
    val cookie = decode("BETA=VALUE1; Domain=www.foo.com; path=/bar")
    val uri = Uri.create("http://www.foo.com/bar/baz")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    val storedCookies = cookieStore.add(uri, List(decode("ALPHA=VALUE2; Domain=www.foo.com; path=/bar")), System.currentTimeMillis()).get(uri)
    storedCookies should have size 2
  }

  it should "expire cookie when set with a date in the past" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/bar")
    val uri = Uri.create("http://www.foo.com/bar")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    val storedCookies = cookieStore
      .add(uri, List(decode("ALPHA=EXPIRED; Domain=www.foo.com; Path=/bar; Expires=Sun, 06 Nov 1994 08:49:37 GMT")), System.currentTimeMillis())
      .get(uri)
    storedCookies shouldBe empty
  }

  it should "have cookie of the same name co-exist if not set on the same domain" in {
    val cookie1 = decode("ALPHA=VALUE1; Domain=www.foo.com")
    val uri1 = Uri.create("http://www.foo.com")
    val cookie2 = decode("ALPHA=VALUE2; Domain=www.bar.com")
    val uri2 = Uri.create("http://www.bar.com")
    val cookieStore = CookieJar(uri1, List(cookie1), System.currentTimeMillis()).add(uri2, List(cookie2), System.currentTimeMillis())

    val storedCookies1 = cookieStore.get(uri1)
    storedCookies1 should have size 1
    storedCookies1.head.value shouldBe "VALUE1"
    val storedCookies2 = cookieStore.get(uri2)
    storedCookies2 should have size 1
    storedCookies2.head.value shouldBe "VALUE2"
  }

  it should "handle missing domain as request host" in {
    val cookie = decode("ALPHA=VALUE1; Path=/")
    val uri = Uri.create("http://www.foo.com")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com")) should have size 1
  }

  // rfc6265#section-5.4: a cookie set without a Domain attribute is host-only and must only be
  // sent back to the exact host that set it, unlike a cookie with an explicit Domain attribute.
  it should "not return a host-only cookie on a subdomain" in {
    val cookie = decode("ALPHA=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("http://foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://sub.foo.com")) shouldBe empty
  }

  it should "not return a host-only cookie on a parent domain" in {
    val cookie = decode("ALPHA=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("http://sub.foo.com"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://foo.com")) shouldBe empty
  }

  it should "handle missing path as /" in {
    val cookie = decode("tooe_token=0b1d81dd02d207491a6e9b0a2af9470da9eb1dad")
    val uri = Uri.create("http://www.foo.com")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com")) should have size 1
  }

  it should "return the cookie when it's issued from a request with a subpath" in {
    val cookie = decode("ALPHA=VALUE; path=/")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com/bar"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com")) should have size 1
  }

  it should "handle missing path as request path when from root dir" in {
    val cookie = decode("ALPHA=VALUE1")
    val uri = Uri.create("http://www.foo.com")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com")) should have size 1
  }

  it should "handle missing path as request path when path is not empty" in {
    val cookie = decode("ALPHA=VALUE1")
    val uri = Uri.create("http://www.foo.com/bar")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/bar")) should have size 1
  }

  it should "handle the domain in a case-insensitive manner" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-5.1.3
    val cookie = decode("ALPHA=VALUE1")
    val uri = Uri.create("http://www.foo.com/bar")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.FoO.com/bar")) should have size 1
  }

  it should "handle the cookie path in a case-sensitive manner" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-5.1.4
    val cookie = decode("ALPHA=VALUE1")
    val uri = Uri.create("http://www.foo.com/foo/bar")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.FoO.com/Foo/bAr")) shouldBe empty
  }

  it should "not take into account the query parameter in the URI" in {
    val cookie = decode("ALPHA=VALUE1; Domain=www.foo.com; path=/")
    val cookieStore = CookieJar(Uri.create("http://www.foo.com/bar?query1"), List(cookie), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://www.foo.com/bar?query2")) should have size 1
  }

  it should "should serve the cookies on a subdomain when the domains match" in {
    val cookie = decode("cookie1=VALUE1; Path=/; Domain=foo.org;")
    val cookieStore = CookieJar(Uri.create("https://x.foo.org/"), List(cookie), System.currentTimeMillis())

    // https://datatracker.ietf.org/doc/html/rfc6265#section-5.1.3
    cookieStore.get(Uri.create("https://y.x.foo.org/")) should have size 1
  }

  it should "should serve the last cookie when they are defined twice" in {
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookie3 = decode("cookie1=VALUE3; Path=/")
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(cookie1, cookie2, cookie3), System.currentTimeMillis())

    val cookies = cookieStore.get(Uri.create("https://foo.org/"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE3"
  }

  it should "should serve cookies based on the host and independently of the port" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("http://foo.org/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookieStore2 = cookieStore.add(Uri.create("https://foo.org:443/moodle/login"), List(cookie2), System.currentTimeMillis())

    val cookies = cookieStore2.get(Uri.create("http://foo.org/moodle/login"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE2"
  }

  it should "properly deal with same name cookies" in {
    val cookie0 = decode("cookie=VALUE0; path=/")
    val cookieStore0 = CookieJar(Uri.create("http://www.foo.com"), List(cookie0), System.currentTimeMillis())

    val cookie1 = decode("cookie=VALUE1; path=/foo/bar/")
    val cookieStore1 = cookieStore0.add(Uri.create("http://www.foo.com/foo/bar"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie=VALUE2; path=/foo/baz/")
    val cookieStore2 = cookieStore1.add(Uri.create("http://www.foo.com/foo/baz"), List(cookie2), System.currentTimeMillis())

    val barCookies = cookieStore2.get(Uri.create("http://www.foo.com/foo/bar/"))
    barCookies should have size 2
    barCookies(0).value shouldBe "VALUE1"
    barCookies(1).value shouldBe "VALUE0"

    val bazCookies = cookieStore2.get(Uri.create("http://www.foo.com/foo/baz/"))
    bazCookies should have size 2
    bazCookies(0).value shouldBe "VALUE2"
    bazCookies(1).value shouldBe "VALUE0"
  }

  it should "properly deal with trailing slashes in paths" in {
    val cookie = decode("JSESSIONID=211D17F016132BCBD31D9ABB31D90960; Path=/app/consumer/; HttpOnly")
    val uri = Uri.create("https://vagrant.moolb.com/app/consumer/j_spring_cas_security_check?ticket=ST-5-Q7gzqPpvG3N3Bb02bm3q-llinder-vagrantmgr.moolb.com")
    val cookieStore = CookieJar(uri, List(cookie), System.currentTimeMillis())

    val cookies = cookieStore.get(Uri.create("https://vagrant.moolb.com/app/consumer/"))
    cookies should have size 1
    cookies(0).value shouldBe "211D17F016132BCBD31D9ABB31D90960"
  }

  it should "return multiple cookies even if they have the same name" in {
    val cookieStore = CookieJar(Uri.create("http://foo.com"), List(decode("JSESSIONID=FOO; Domain=.foo.com")), System.currentTimeMillis())
    val newCookieStore = cookieStore.add(Uri.create("http://sub.foo.com"), List(decode("JSESSIONID=BAR; Domain=sub.foo.com")), System.currentTimeMillis())
    val cookies = newCookieStore.get(Uri.create("http://sub.foo.com"))

    cookies should have size 2
    cookies(0).value shouldBe "FOO"
    cookies(1).value shouldBe "BAR"

    encode(cookies: _*) shouldBe "JSESSIONID=FOO; JSESSIONID=BAR"
  }

  it should "should serve cookies based on the uri scheme" in {
    // rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("https://foo.org/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookieStore2 = cookieStore.add(Uri.create("https://foo.org:443/moodle/login"), List(cookie2), System.currentTimeMillis())

    val cookie3 = decode("cookie1=VALUE3; Path=/; Secure")
    val cookieStore3 = cookieStore2.add(Uri.create("https://foo.org:443/moodle/login"), List(cookie3), System.currentTimeMillis())

    val cookies = cookieStore3.get(Uri.create("https://foo.org/moodle/login"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE3"
    cookies.head.isSecure shouldBe true
  }

  it should "should send secure cookies to localhost" in {
    // rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/; Secure")
    val cookieStore = CookieJar(Uri.create("http://localhost/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookies = cookieStore.get(Uri.create("http://localhost/moodle/login"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE1"
    cookies.head.isSecure shouldBe true
  }

  it should "should also serve non secure cookies based on the uri scheme" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("https://foo.org/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookieStore2 = cookieStore.add(Uri.create("https://foo.org:443/moodle/login"), List(cookie2), System.currentTimeMillis())

    val cookie3 = decode("cookie1=VALUE3; Path=/; HttpOnly")
    val cookieStore3 = cookieStore2.add(Uri.create("https://foo.org:443/moodle/login"), List(cookie3), System.currentTimeMillis())

    val cookies = cookieStore3.get(Uri.create("https://foo.org/moodle/login"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE3"
    cookies.head.isSecure shouldBe false
  }

  it should "should not serve secure cookies for a default retrieved http uri scheme" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("http://foo.org/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookieStore2 = cookieStore.add(Uri.create("http://foo.org:443/moodle/login"), List(cookie2), System.currentTimeMillis())

    val cookie3 = decode("cookie1=VALUE3; Path=/; Secure")
    val cookieStore3 = cookieStore2.add(Uri.create("https://foo.org/moodle/login"), List(cookie3), System.currentTimeMillis())

    val cookies = cookieStore3.get(Uri.create("http://foo.org/moodle/login"))
    cookies should have size 0
  }

  it should "should serve secure cookies for a specifically retrieved http uri scheme" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-1 Cookies for a given host are shared  across all the ports on that host
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookieStore = CookieJar(Uri.create("http://foo.org/moodle/"), List(cookie1), System.currentTimeMillis())

    val cookie2 = decode("cookie1=VALUE2; Path=/")
    val cookieStore2 = cookieStore.add(Uri.create("http://foo.org:443/moodle/login"), List(cookie2), System.currentTimeMillis())

    val cookie3 = decode("cookie1=VALUE3; Path=/; Secure")
    val cookieStore3 = cookieStore2.add(Uri.create("https://foo.org/moodle/login"), List(cookie3), System.currentTimeMillis())

    val cookies = cookieStore3.get(Uri.create("https://foo.org/moodle/login"))
    cookies should have size 1
    cookies.head.value shouldBe "VALUE3"
    cookies.head.isSecure shouldBe true
  }

  it should "ignore a Secure cookie set from a non-secure origin" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7
    val cookieStore = CookieJar(Uri.create("http://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://foo.org/")) shouldBe empty
  }

  it should "accept a Secure cookie set from localhost over http" in {
    // localhost is a secure context
    val cookieStore = CookieJar(Uri.create("http://localhost/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://localhost/")).map(_.value) shouldBe List("VALUE1")
  }

  it should "not let a non-secure origin overwrite a Secure cookie" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())
      .add(Uri.create("http://foo.org/"), List(decode("cookie1=VALUE2; Path=/")), System.currentTimeMillis())

    val cookies = cookieStore.get(Uri.create("https://foo.org/"))
    cookies.map(_.value) shouldBe List("VALUE1")
    cookies.head.isSecure shouldBe true
  }

  it should "not let a non-secure origin delete a Secure cookie" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())
      .add(Uri.create("http://foo.org/"), List(decode("cookie1=; Path=/; Max-Age=0")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://foo.org/")).map(_.value) shouldBe List("VALUE1")
  }

  it should "not let a non-secure origin shadow a Secure cookie with a more specific path" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())
      .add(Uri.create("http://foo.org/bar/"), List(decode("cookie1=VALUE2; Path=/bar")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://foo.org/bar/baz")).map(_.value) shouldBe List("VALUE1")
  }

  it should "not let a non-secure origin shadow a Secure cookie from a parent domain" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7
    val cookieStore =
      CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Domain=foo.org; Secure")), System.currentTimeMillis())
        .add(Uri.create("http://sub.foo.org/"), List(decode("cookie1=VALUE2; Path=/")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://sub.foo.org/")).map(_.value) shouldBe List("VALUE1")
  }

  it should "let a non-secure origin set a cookie with the same name as a Secure cookie on a less specific path" in {
    // draft-ietf-httpbis-rfc6265bis#section-5.7: the new cookie's path doesn't path-match the Secure cookie's one
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/bar; Secure")), System.currentTimeMillis())
      .add(Uri.create("http://foo.org/"), List(decode("cookie1=VALUE2; Path=/")), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://foo.org/")).map(_.value) shouldBe List("VALUE2")
  }

  it should "let a non-secure origin set a cookie with the same name as a Secure cookie on an unrelated domain" in {
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())
      .add(Uri.create("http://bar.org/"), List(decode("cookie1=VALUE2; Path=/")), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://bar.org/")).map(_.value) shouldBe List("VALUE2")
  }

  it should "let a secure origin overwrite a Secure cookie with a non-secure one" in {
    val cookieStore = CookieJar(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())
      .add(Uri.create("https://foo.org/"), List(decode("cookie1=VALUE2; Path=/")), System.currentTimeMillis())

    cookieStore.get(Uri.create("http://foo.org/")).map(_.value) shouldBe List("VALUE2")
  }

  it should "store Secure cookies added with the DSL whatever the scheme" in {
    // addCookie has no origin
    val cookieStore = CookieJar.Empty.add("foo.org", "/", List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis())

    cookieStore.get(Uri.create("https://foo.org/")).map(_.value) shouldBe List("VALUE1")
  }

  "find" should "collect all cookies matching criteria" in {
    val cookie1 = decode("cookie1=VALUE1; Path=/")
    val cookie2 = decode("cookie2=VALUE2; Path=/")
    val cookie3 = decode("cookie1=VALUE3; Path=/foo; Secure")
    val cookie4 = decode("cookie1=VALUE4; Path=/; Secure")
    val cookieStore =
      CookieJar(Uri.create("https://domain1.com/moodle/"), List(cookie1, cookie2, cookie3), System.currentTimeMillis())
        .add(Uri.create("https://domain2.com/moodle"), List(cookie4), System.currentTimeMillis())

    cookieStore.find("cookie1", "domain1.com", None, None).map(_.value) shouldBe List("VALUE1", "VALUE3")
    cookieStore.find("cookie1", "domain1.com", Some("/"), None).map(_.value) shouldBe List("VALUE1")
    cookieStore.find("cookie1", "domain1.com", None, Some(true)).map(_.value) shouldBe List("VALUE3")
    cookieStore.find("cookie1", "domain1.com", None, Some(false)).map(_.value) shouldBe List("VALUE1")
    cookieStore.find("cookie1", "domain1.com", Some("/"), Some(true)).map(_.value) shouldBe Nil
  }

  it should "not expose a host-only cookie on a subdomain" in {
    val cookieStore = CookieJar(Uri.create("http://foo.com"), List(decode("ALPHA=VALUE1; Path=/")), System.currentTimeMillis())

    cookieStore.find("ALPHA", "foo.com", None, None).map(_.value) shouldBe List("VALUE1")
    cookieStore.find("ALPHA", "sub.foo.com", None, None) shouldBe Nil
  }

  it should "still expose a domain cookie on a subdomain" in {
    val cookieStore = CookieJar(Uri.create("http://foo.com"), List(decode("ALPHA=VALUE1; Path=/; Domain=foo.com")), System.currentTimeMillis())

    cookieStore.find("ALPHA", "sub.foo.com", None, None).map(_.value) shouldBe List("VALUE1")
  }

  it should "keep the creation time, hence the position, of a cookie that gets replaced" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-5.3 step 11.3
    val uri = Uri.create("http://foo.com")
    val cookieStore = CookieJar.Empty
      .add(uri, List(decode("ALPHA=VALUE1; Path=/")), 1000)
      .add(uri, List(decode("BETA=VALUE2; Path=/")), 2000)
      .add(uri, List(decode("ALPHA=VALUE3; Path=/")), 3000)

    cookieStore.get(uri).map(cookie => cookie.name -> cookie.value) shouldBe List("ALPHA" -> "VALUE3", "BETA" -> "VALUE2")
  }

  it should "send the cookies with the longest paths first, then the oldest ones first, whatever the order they were stored in" in {
    // https://datatracker.ietf.org/doc/html/rfc6265#section-5.4 step 2
    val uri = Uri.create("http://foo.com/a/b/c")
    val cookies = List(
      "ROOT_NEW=1; Path=/" -> 5000L,
      "DEEP_OLD=1; Path=/a/b" -> 1000L,
      "ROOT_OLD=1; Path=/" -> 2000L,
      "MID=1; Path=/a" -> 4000L,
      "DEEP_NEW=1; Path=/a/c" -> 3000L,
      "OTHER=1; Path=/z" -> 500L,
      "ROOT_MID=1; Path=/" -> 2500L
    )
    val expected = List("DEEP_OLD", "MID", "ROOT_OLD", "ROOT_MID", "ROOT_NEW")

    // every insertion order of a store this small would be too much, rotations are enough to exercise the sort
    cookies.indices.foreach { rotation =>
      val (end, start) = cookies.splitAt(rotation)
      val cookieStore = (start ::: end).foldLeft(CookieJar.Empty) { case (jar, (cookie, creationTime)) =>
        jar.add(uri, List(decode(cookie)), creationTime)
      }
      cookieStore.get(uri).map(_.name) shouldBe expected
    }
  }

  it should "send cookies with paths of the same length that were created at the same time in a stable order" in {
    val uri = Uri.create("http://foo.com/")
    val cookieStore = CookieJar(uri, List(decode("ALPHA=1; Path=/"), decode("BETA=1; Path=/"), decode("GAMMA=1; Path=/")), 1000)

    cookieStore.get(uri).map(_.name) shouldBe cookieStore.get(uri).map(_.name)
    cookieStore.get(uri).map(_.name).sorted shouldBe List("ALPHA", "BETA", "GAMMA")
  }

  it should "consider the whole 127.0.0.0/8 range, and only it, as a secure context" in {
    def secureCookieIsStored(host: String): Boolean = {
      val uri = Uri.create(s"http://$host/")
      CookieJar(uri, List(decode("cookie1=VALUE1; Path=/; Secure")), System.currentTimeMillis()).get(uri).nonEmpty
    }

    for (host <- Seq("127.0.0.1", "127.1.2.3", "127.255.255.255", "127.0.0.001")) {
      withClue(host)(secureCookieIsStored(host) shouldBe true)
    }
    for (
      host <- Seq("127.0.0", "127.0.0.", "127.0.0.1.", "127.0.0.1.2", "127..0.1", "127.0.0.1234", "127.0.0.a", "127.0.0.1.foo.com", "128.0.0.1", "1127.0.0.1")
    ) {
      withClue(host)(secureCookieIsStored(host) shouldBe false)
    }
  }
}
