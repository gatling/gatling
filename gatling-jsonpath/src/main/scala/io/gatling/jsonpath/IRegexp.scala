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

package io.gatling.jsonpath

import java.{ lang => jl }
import java.util.regex.{ Pattern, PatternSyntaxException }

/**
 * I-Regexp (RFC 9485), the regular expressions of the `match()` and `search()` functions of RFC 9535, translated into Java regular expressions.
 *
 * The translation:
 *   - rejects what isn't valid I-Regexp, eg backreferences, lookarounds, lazy quantifiers or Unicode blocks
 *   - translates `.` into `[^\n\r]`, as it matches any character but line feeds and carriage returns, including `\u2028` and `\u2029`
 *   - makes groups non-capturing, as I-Regexp doesn't capture
 *   - escapes the literal characters, as some are special in Java regular expressions, eg `&` in character classes
 *   - translates `^` and `$` into anchors at the beginning and at the end of the input, as the JSONPath Compliance Test Suite expects, while RFC 9485 considers
 *     them literal characters
 */
private[jsonpath] object IRegexp {
  // RFC 9485 §3: only the general categories, not the blocks
  private val Categories = Set(
    "L",
    "Lu",
    "Ll",
    "Lt",
    "Lm",
    "Lo",
    "M",
    "Mn",
    "Mc",
    "Me",
    "N",
    "Nd",
    "Nl",
    "No",
    "P",
    "Pc",
    "Pd",
    "Ps",
    "Pe",
    "Pi",
    "Pf",
    "Po",
    "Z",
    "Zs",
    "Zl",
    "Zp",
    "S",
    "Sm",
    "Sc",
    "Sk",
    "So",
    "C",
    "Cc",
    "Cf",
    "Co",
    "Cn"
  )

  private final class InvalidIRegexpException extends RuntimeException(null, null, false, false)

  /**
   * @param regex
   *   an I-Regexp
   * @return
   *   the compiled pattern, None if the regex isn't a valid I-Regexp
   */
  def compile(regex: String): Option[Pattern] =
    try {
      Some(Pattern.compile(new Translator(regex).translate()))
    } catch {
      case _: InvalidIRegexpException | _: PatternSyntaxException => None
    }

  private final class Translator(regex: String) {
    private var pos = 0
    private val sb = new jl.StringBuilder(regex.length * 2)

    private def invalid(): Nothing = throw new InvalidIRegexpException
    private def hasNext: Boolean = pos < regex.length
    private def peek: Int = regex.codePointAt(pos)
    private def peekIs(c: Char): Boolean = hasNext && regex.charAt(pos) == c
    private def next(): Int = {
      val c = peek
      pos += Character.charCount(c)
      c
    }
    private def expect(c: Char): Unit = if (peekIs(c)) next() else invalid()
    private def isDigit(c: Int): Boolean = c >= '0' && c <= '9'

    private def appendLiteral(c: Int): Unit =
      if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) {
        // a lone surrogate isn't a character
        invalid()
      } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || isDigit(c)) {
        sb.appendCodePoint(c)
      } else {
        sb.append("\\x{").append(Integer.toHexString(c)).append('}')
      }

    def translate(): String = {
      regexp()
      // eg an unbalanced closing parenthesis
      if (hasNext) invalid()
      sb.toString
    }

    // i-regexp = branch *( "|" branch )
    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    private def regexp(): Unit = {
      branch()
      while (peekIs('|')) {
        next()
        sb.append('|')
        branch()
      }
    }

    // branch = *piece
    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    private def branch(): Unit =
      while (hasNext && !peekIs('|') && !peekIs(')')) {
        piece()
      }

    // piece = atom [ quantifier ]
    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    private def piece(): Unit = {
      atom()
      if (peekIs('*') || peekIs('+') || peekIs('?')) {
        sb.appendCodePoint(next())
      } else if (peekIs('{')) {
        rangeQuantifier()
      }
    }

    // range-quantifier = "{" QuantExact [ "," [ QuantExact ] ] "}"
    private def rangeQuantifier(): Unit = {
      expect('{')
      sb.append('{')
      quantExact()
      if (peekIs(',')) {
        next()
        sb.append(',')
        if (hasNext && isDigit(peek)) quantExact()
      }
      expect('}')
      sb.append('}')
    }

    // QuantExact = 1*%x30-39
    private def quantExact(): Unit = {
      if (!hasNext || !isDigit(peek)) invalid()
      while (hasNext && isDigit(peek)) {
        sb.appendCodePoint(next())
      }
    }

    // atom = NormalChar / charClass / ( "(" i-regexp ")" )
    @SuppressWarnings(Array("org.wartremover.warts.Recursion"))
    private def atom(): Unit =
      next() match {
        case '(' =>
          sb.append("(?:")
          regexp()
          expect(')')
          sb.append(')')
        case '.'                                           => sb.append("[^\\n\\r]")
        case '['                                           => charClassExpr()
        case '\\'                                          => escape()
        case '^'                                           => sb.append('^')
        case '$'                                           => sb.append("\\z")
        case ')' | '*' | '+' | '?' | ']' | '{' | '|' | '}' => invalid()
        case c                                             => appendLiteral(c)
      }

    // SingleCharEsc = "\" ( %x28-2B / "-" / "." / "?" / %x5B-5E / %s"n" / %s"r" / %s"t" / %x7B-7D ), the backslash being consumed
    private def singleCharEsc(): Option[Int] =
      peek match {
        case 'n'                                                                                => next(); Some('\n')
        case 'r'                                                                                => next(); Some('\r')
        case 't'                                                                                => next(); Some('\t')
        case '(' | ')' | '*' | '+' | '-' | '.' | '?' | '[' | '\\' | ']' | '^' | '{' | '|' | '}' => Some(next())
        case _                                                                                  => None
      }

    // charClassEsc = catEsc / complEsc, the backslash being consumed
    private def charClassEsc(): Unit = {
      val p = next()
      expect('{')
      val end = regex.indexOf('}', pos)
      if (end == -1) invalid()
      val category = regex.substring(pos, end)
      if (!Categories.contains(category)) invalid()
      pos = end + 1
      sb.append('\\').appendCodePoint(p).append('{').append(category).append('}')
    }

    private def escape(): Unit = {
      if (!hasNext) invalid()
      singleCharEsc() match {
        case Some(c) => appendLiteral(c)
        case _       => if (peekIs('p') || peekIs('P')) charClassEsc() else invalid()
      }
    }

    // CCchar = ( %x00-2C / %x2E-5A / %x5E-D7FF / %xE000-10FFFF ) / SingleCharEsc
    private def ccChar(): Int = {
      if (!hasNext) invalid()
      next() match {
        case '\\'            => if (hasNext) singleCharEsc().getOrElse(invalid()) else invalid()
        case '-' | '[' | ']' => invalid()
        case c               => c
      }
    }

    private def dashBeforeClosingBracket: Boolean = peekIs('-') && pos + 1 < regex.length && regex.charAt(pos + 1) == ']'

    // CCE1 = ( CCchar [ "-" CCchar ] ) / charClassEsc
    private def cce1(): Unit =
      if (peekIs('\\') && pos + 1 < regex.length && (regex.charAt(pos + 1) == 'p' || regex.charAt(pos + 1) == 'P')) {
        next()
        charClassEsc()
      } else {
        val start = ccChar()
        appendLiteral(start)
        if (peekIs('-') && !dashBeforeClosingBracket) {
          next()
          val end = ccChar()
          if (end < start) invalid()
          sb.append('-')
          appendLiteral(end)
        }
      }

    // charClassExpr = "[" [ "^" ] ( "-" / CCE1 ) *CCE1 [ "-" ] "]", the opening bracket being consumed
    private def charClassExpr(): Unit = {
      sb.append('[')
      if (peekIs('^')) {
        next()
        sb.append('^')
      }
      if (peekIs('-')) {
        next()
        appendLiteral('-')
      } else {
        cce1()
      }
      while (hasNext && !peekIs(']') && !dashBeforeClosingBracket) {
        cce1()
      }
      if (peekIs('-')) {
        next()
        appendLiteral('-')
      }
      expect(']')
      sb.append(']')
    }
  }
}
