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

import com.fasterxml.jackson.databind.{ JsonNode, ObjectMapper }
import com.fasterxml.jackson.databind.node.{ BooleanNode, DoubleNode, IntNode, NullNode, TextNode }
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.{ MatchResult, Matcher }
import org.scalatest.matchers.should.Matchers

class JsonPathSpec extends AnyFlatSpec with Matchers with JsonPathMatchers {
  private val mapper = new ObjectMapper

  private def parseJson(s: String) = mapper.readValue(s, classOf[JsonNode])
  private def bool(b: Boolean) = BooleanNode.valueOf(b)
  private def int(i: Int) = IntNode.valueOf(i)
  private def double(f: Double) = DoubleNode.valueOf(f)
  private def text(s: String) = TextNode.valueOf(s)
  private def nullNode: Any = NullNode.instance

  // Goessner JSON exemple

  private val book1 = """{"category":"reference","author":"Nigel Rees","title":"Sayings of the Century","price":8.95}"""
  private val book2 = """{"category":"fiction","author":"Evelyn Waugh","title":"Sword of Honour","price":12.99}"""
  private val book3 = """{"category":"fiction","author":"Herman Melville","title":"Moby Dick","isbn":"0-553-21311-3","price":8.99}"""
  private val book4 = """{"category":"fiction","author":"J. R. R. Tolkien","title":"The Lord of the Rings","isbn":"0-395-19395-8","price":22.99}"""
  private val allBooks = s"[$book1,$book2,$book3,$book4]"
  private val bicycle = """{"color":"red","price":19.95}"""
  private val allStore = s"""{"book":$allBooks, "bicycle":$bicycle}"""
  private val goessnerData = s"""{"store":$allStore}"""
  private val goessnerJson = parseJson(goessnerData)

  private val json = """[
                       |    {
                       |        "id":19434,
                       |        "foo":1,
                       |        "company":
                       |        {
                       |            "id":18971
                       |        },
                       |        "owner":
                       |        {
                       |            "id":18957
                       |        },
                       |        "process":
                       |        {
                       |            "id":18972
                       |        }
                       |    },
                       |    {
                       |        "id":19435,
                       |        "foo":2,
                       |        "company":
                       |        {
                       |            "id":18972
                       |        },
                       |        "owner":
                       |        {
                       |            "id":18957
                       |        },
                       |        "process":
                       |        {
                       |            "id":18974
                       |        }
                       |    }
                       |]""".stripMargin

  private val veggies = """[
                          |    {
                          |        "vegetable": {
                          |            "name": "peas",
                          |            "color": "green"
                          |        },
                          |        "meet": {
                          |            "name":"beef",
                          |            "color":"red"
                          |        }
                          |    },
                          |    {
                          |        "vegetable": {
                          |            "name": "potato",
                          |            "color": "yellow"
                          |        },
                          |        "meet": {
                          |            "name":"lamb",
                          |            "color":"brown"
                          |        }
                          |    }
                          |]""".stripMargin

  private val searches = """[
                           |  {
                           |    "changes": [
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "520"
                           |        },
                           |        [
                           |          "0",
                           |          {
                           |            "id": "520",
                           |            "location": "foo",
                           |            "v": {
                           |              "action": ""
                           |            }
                           |          },
                           |          [
                           |            "actions",
                           |            {
                           |
                           |            },
                           |            [
                           |              "action",
                           |              {
                           |                "key": "1",
                           |                "kc": 81,
                           |                "mk": [
                           |                  "18",
                           |                  "16",
                           |                  "17"
                           |                ]
                           |              }
                           |            ],
                           |            [
                           |              "action",
                           |              {
                           |                "key": "2",
                           |                "kc": 13,
                           |                "mk": [
                           |
                           |                ]
                           |              }
                           |            ],
                           |            [
                           |              "action",
                           |              {
                           |                "key": "3",
                           |                "kc": 13,
                           |                "mk": [
                           |
                           |                ]
                           |              }
                           |            ]
                           |          ]
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "1012"
                           |        },
                           |        [
                           |          "23",
                           |          {
                           |            "id": "1012",
                           |            "multiselectmode": 1,
                           |            "selectmode": "multi",
                           |            "cols": 13,
                           |            "rows": 19,
                           |            "firstrow": 0,
                           |            "totalrows": 20,
                           |            "pagelength": 19,
                           |            "colheaders": true,
                           |            "colfooters": false,
                           |            "vcolorder": [
                           |              "1",
                           |              "2",
                           |              "3",
                           |              "4",
                           |              "5",
                           |              "6",
                           |              "7",
                           |              "8",
                           |              "9",
                           |              "10",
                           |              "11",
                           |              "12",
                           |              "13"
                           |            ],
                           |            "pb-ft": 0,
                           |            "pb-l": 18,
                           |            "clearKeyMap": true,
                           |            "v": {
                           |              "selected": [
                           |
                           |              ],
                           |              "firstvisible": 0,
                           |              "sortcolumn": "null",
                           |              "sortascending": true,
                           |              "reqrows": -1,
                           |              "reqfirstrow": -1,
                           |              "columnorder": [
                           |                "1",
                           |                "2",
                           |                "3",
                           |                "4",
                           |                "5",
                           |                "6",
                           |                "7",
                           |                "8",
                           |                "9",
                           |                "10",
                           |                "11",
                           |                "12",
                           |                "13"
                           |              ],
                           |              "collapsedcolumns": [
                           |
                           |              ],
                           |              "noncollapsiblecolumns": [
                           |                "1"
                           |              ]
                           |            }
                           |          },
                           |          [
                           |            "rows",
                           |            {
                           |
                           |            },
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 191,
                           |                "style-4": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 192,
                           |                "style-5": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 193,
                           |                "style-4": "perfectMatch",
                           |                "style-5": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 194,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 195,
                           |                "style-4": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 196
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 197
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 198
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 199
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 200
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 201
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 202
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 203
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 204,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 205,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 206,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 207,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 208,
                           |                "style-4": "perfectMatch",
                           |                "style-10": "perfectMatch"
                           |              },
                           |              ""
                           |            ],
                           |            [
                           |              "tr",
                           |              {
                           |                "key": 209
                           |              },
                           |              ""
                           |            ]
                           |          ],
                           |          [
                           |            "visiblecolumns",
                           |            {
                           |
                           |            },
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "1",
                           |                "caption": "foo",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "2",
                           |                "caption": "bar",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "3",
                           |                "caption": "baz",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "4",
                           |                "caption": "too",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "5",
                           |                "caption": "xxx",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "6",
                           |                "caption": "yyy",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "7",
                           |                "caption": "zzz",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "8",
                           |                "caption": "aaa",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "9",
                           |                "caption": "bbb",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "10",
                           |                "caption": "ccc",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "11",
                           |                "caption": "ddd2",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "12",
                           |                "caption": "eee",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ],
                           |            [
                           |              "column",
                           |              {
                           |                "cid": "13",
                           |                "caption": "fff",
                           |                "fcaption": "",
                           |                "sortable": true
                           |              }
                           |            ]
                           |          ]
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "997"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "997"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "1011"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "1011"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "996"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "996"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "994"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "994"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "999"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "999"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "993"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "993"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "995"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "995"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "1003"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "1003"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "990"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "990"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "992"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "992"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "1005"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "1005"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "1001"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "1001"
                           |          }
                           |        ]
                           |      ],
                           |      [
                           |        "change",
                           |        {
                           |          "pid": "991"
                           |        },
                           |        [
                           |          "1",
                           |          {
                           |            "id": "991"
                           |          }
                           |        ]
                           |      ]
                           |    ],
                           |    "state": {
                           |      "520": {
                           |        "pollInterval": -1
                           |      },
                           |      "1011": {
                           |        "text": "(20)"
                           |      }
                           |    },
                           |    "types": {
                           |      "520": "0",
                           |      "990": "1",
                           |      "991": "1",
                           |      "992": "1",
                           |      "993": "1",
                           |      "994": "1",
                           |      "995": "1",
                           |      "996": "1",
                           |      "997": "1",
                           |      "999": "1",
                           |      "1001": "1",
                           |      "1003": "1",
                           |      "1005": "1",
                           |      "1011": "1",
                           |      "1012": "23"
                           |    },
                           |    "hierarchy": {
                           |      "520": [
                           |        "983",
                           |        "521",
                           |        "984"
                           |      ],
                           |      "990": [
                           |
                           |      ],
                           |      "991": [
                           |
                           |      ],
                           |      "992": [
                           |
                           |      ],
                           |      "993": [
                           |
                           |      ],
                           |      "994": [
                           |
                           |      ],
                           |      "995": [
                           |
                           |      ],
                           |      "996": [
                           |
                           |      ],
                           |      "997": [
                           |
                           |      ],
                           |      "999": [
                           |
                           |      ],
                           |      "1001": [
                           |
                           |      ],
                           |      "1003": [
                           |
                           |      ],
                           |      "1005": [
                           |
                           |      ],
                           |      "1011": [
                           |
                           |      ],
                           |      "1012": [
                           |
                           |      ]
                           |    },
                           |    "rpc": [
                           |
                           |    ],
                           |    "meta": {
                           |
                           |    },
                           |    "resources": {
                           |
                           |    },
                           |    "timings": [
                           |      4509,
                           |      1
                           |    ]
                           |  }
                           |]""".stripMargin

  private val valuesWithParensAndBraces =
    """{
      |  "error": {
      |     "id": 1,
      |    "message1": "bar(baz)",
      |    "message2": "bar[baz]"
      |  }
      |}""".stripMargin

  //////////////

  "Incorrect JsonPath expressions" should "be handled properly" in {
    JsonPath.query("€.$", goessnerJson) shouldBe Symbol("left")
  }

  "Keys starting with number" should "be handled properly" in {
    val json = parseJson(""" {"a": "b", "2": 2, "51a": "t"} """)
    JsonPath.query("$.2", json) should findOrderedElements(int(2))
    JsonPath.query("$.51a", json) should findOrderedElements(text("t"))
  }

  "Support of Goessner test cases" should "work with test set 1" in {
    val json = parseJson("""{"a":"a","b":"b","c d":"e"}""")
    JsonPath.query("$.a", json) should findElements(text("a"))
    JsonPath.query("$['a']", json) should findElements(text("a"))
    // Not supported syntax "$.'c d'", here is an alternative to it
    JsonPath.query("$['c d']", json) should findElements(text("e"))
    JsonPath.query("$.*", json) should findElements(text("a"), text("b"), text("e"))
    JsonPath.query("$['*']", json) should findElements()
    JsonPath.query("$[*]", json) should findElements(text("a"), text("b"), text("e"))
  }

  it should "work with test set 2" in {
    val json = parseJson("""[ 1, "2", 3.14, true, null ]""")
    JsonPath.query("$[0]", json) should findOrderedElements(int(1))
    JsonPath.query("$[4]", json) should findOrderedElements(nullNode)
    JsonPath.query("$[*]", json) should findOrderedElements(
      int(1),
      text("2"),
      double(3.14),
      bool(true),
      nullNode
    )
    JsonPath.query("$[-1:]", json) should findOrderedElements(nullNode)
  }

  it should "work with test set 3" in {
    val json = parseJson("""{ "points": [
          				             { "id":"i1", "x": 4, "y":-5 },
          				             { "id":"i2", "x":-2, "y": 2, "z":1 },
          				             { "id":"i3", "x": 8, "y": 3 },
          				             { "id":"i4", "x":-6, "y":-1 },
          				             { "id":"i5", "x": 0, "y": 2, "z":1 },
          				             { "id":"i6", "x": 1, "y": 4 }
          				           ]
          				         }""")

    JsonPath.query("$.points[1]", json) should findOrderedElements(parseJson("""{ "id":"i2", "x":-2, "y": 2, "z":1 }"""))
    JsonPath.query("$.points[4].x", json) should findOrderedElements(int(0))
    JsonPath.query("$.points[?(@['id']=='i4')].x", json) should findOrderedElements(int(-6))
    JsonPath.query("$.points[*].x", json) should findOrderedElements(int(4), int(-2), int(8), int(-6), int(0), int(1))
    // Non supported syntax "$['points'][?(@['x']*@['x']+@['y']*@['y'] > 50)].id"
    JsonPath.query("$['points'][?(@['y'] >= 3)].id", json) should findOrderedElements(text("i3"), text("i6"))
    JsonPath.query("$.points[?(@['z'])].id", json) should findOrderedElements(text("i2"), text("i5"))
    // Non supported syntax "$.points[(count(@)-1)].id"
  }

  it should "work with boolean filters" in {
    val json = parseJson("""{ "conditions":
          			[true, false, true]
          		}""")

    JsonPath.query("$.conditions[?(@ == true)]", json) should findElements(bool(true), bool(true))
    JsonPath.query("$.conditions[?(@ == false)]", json) should findElements(bool(false))
    JsonPath.query("$.conditions[?(false == @)]", json) should findElements(bool(false))
  }

  it should "work with nested boolean filters" in {
    val json = parseJson("""{ "conditions":
          			[
          				{ "id": "i1", "condition": true },
          				{ "id": "i2", "condition": false }
          			]
          		}""")

    JsonPath.query("$.conditions[?(@['condition'] == true)].id", json) should findElements(text("i1"))
    JsonPath.query("$.conditions[?(@['condition'] == false)].id", json) should findElements(text("i2"))
  }

  "Wildcard" should "select all the elements of an array with the dot notation" in {
    JsonPath.query("$.*", parseJson("[1, 2]")) should findOrderedElements(int(1), int(2))
    JsonPath.query("$.store.book.*.author", goessnerJson) should findOrderedElements(
      text("Nigel Rees"),
      text("Evelyn Waugh"),
      text("Herman Melville"),
      text("J. R. R. Tolkien")
    )
  }

  it should "select the member values of an object with the bracket notation" in {
    JsonPath.query("$[*]", parseJson("""{"a": 1, "b": 2}""")) should findOrderedElements(int(1), int(2))
    JsonPath.query("$.store[*].color", goessnerJson) should findOrderedElements(text("red"))
  }

  it should "not be confused with a quoted name" in {
    val json = parseJson("""{"*": 1, "a": 2}""")
    JsonPath.query("$['*']", json) should findOrderedElements(int(1))
    JsonPath.query("""$["*"]""", json) should findOrderedElements(int(1))
    JsonPath.query("$['*','a']", json) should findOrderedElements(int(1), int(2))
    JsonPath.query("$[*]", json) should findOrderedElements(int(1), int(2))
  }

  it should "select nothing in a scalar" in {
    JsonPath.query("$.*", parseJson("1")) should findOrderedElements()
    JsonPath.query("$[*]", parseJson("1")) should findOrderedElements()
  }

  "Field accessors" should "work with a simple object" in {
    val json = parseJson("""{"foo" : "bar"}""")
    JsonPath.query("$.*", json) should findElements(text("bar"))
    JsonPath.query("$.foo", json) should findElements(text("bar"))
    JsonPath.query("$..foo", json) should findElements(text("bar"))
    JsonPath.query("$.bar", json) should findElements()
  }

  it should "work with nested objects" in {
    val json = parseJson(""" { "foo" : {"bar" : "baz"} }""")
    val x = JsonPath.query("$.foo", json)
    val expected = mapper.getNodeFactory.objectNode
    expected.put("bar", "baz")
    x should findElements(expected)
    JsonPath.query("$.foo.bar", json) should findElements(text("baz"))
    JsonPath.query("$..bar", json) should findElements(text("baz"))
  }

  it should "work with arrays" in {
    val json = parseJson("""{"foo":[{"lang":"en"},{"lang":"fr"}]}""")
    JsonPath.query("$.foo[*].lang", json) should findOrderedElements(text("en"), text("fr"))
  }

  it should "work with null elements when fetching node" in {
    val json = parseJson("""{"foo":null}""")
    JsonPath.query("$.foo", json) should findElements(nullNode)
  }

  it should "work with null elements when fetching children" in {
    val json = parseJson("""{"foo":null}""")
    JsonPath.query("$.foo[*]", json) should findElements()
  }

  it should "work with nested arrays" in {
    val json = parseJson("""[[{"foo":1}]]""")
    JsonPath.query("$.foo", json) should findOrderedElements()
    JsonPath.query("$..foo", json) should findOrderedElements(int(1))
    JsonPath.query("$[0][0].foo", json) should findOrderedElements(int(1))
  }

  "Field accessors" should "support the empty name" in {
    val json = parseJson("""{"": 1, "a": 2}""")
    JsonPath.query("$['']", json) should findOrderedElements(int(1))
    JsonPath.query("""$[""]""", json) should findOrderedElements(int(1))
    JsonPath.query("$['', 'a']", json) should findOrderedElements(int(1), int(2))
  }

  "Quoted strings" should "keep their leading and trailing whitespaces" in {
    val json = parseJson("""{" a": 1, "a": 2, "a ": 3}""")
    JsonPath.query("$[' a']", json) should findOrderedElements(int(1))
    JsonPath.query("""$[" a"]""", json) should findOrderedElements(int(1))
    JsonPath.query("$['a ']", json) should findOrderedElements(int(3))
    JsonPath.query("$[ 'a' , ' a' ]", json) should findOrderedElements(int(2), int(1))
    JsonPath.query("$[?(@.a == ' x')]", parseJson("""[{"a": " x"}, {"a": "x"}]""")) should findOrderedElements(parseJson("""{"a": " x"}"""))
    JsonPath.query("$[?(@.a == \"  \")]", parseJson("""[{"a": "  "}, {"a": ""}]""")) should findOrderedElements(parseJson("""{"a": "  "}"""))
  }

  "Quoted strings" should "decode escape sequences" in {
    val json = parseJson("""{"a\\b": 1, "A": 2, "a\nb": 3, "a'b\"c": 4}""")
    JsonPath.query("""$['a\\b']""", json) should findOrderedElements(int(1))
    JsonPath.query("$['\\u0041']", json) should findOrderedElements(int(2))
    JsonPath.query("""$["a\nb"]""", json) should findOrderedElements(int(3))
    JsonPath.query("""$['a\'b"c']""", json) should findOrderedElements(int(4))
    JsonPath.query("""$["a'b\"c"]""", json) should findOrderedElements(int(4))
    JsonPath.query("""$[?(@.a == "x\ny")]""", parseJson("""[{"a": "x\ny"}, {"a": "x\\ny"}]""")) should findOrderedElements(
      parseJson("""{"a": "x\ny"}""")
    )
  }

  they should "reject invalid escape sequences" in {
    JsonPath.compile("""$['\x']""") shouldBe Left(JPError("Invalid escape sequence \\x"))
    JsonPath.compile("""$[?(@.a == "\x")]""") shouldBe Left(JPError("Invalid escape sequence \\x"))
    JsonPath.query("$[?(@.a == '\\u12')]", goessnerJson) shouldBe Symbol("left")
  }

  "Dot notation" should "reject quotes" in {
    JsonPath.compile("$.a.'b'") shouldBe Symbol("left")
    JsonPath.compile("""$.a."b"""") shouldBe Symbol("left")
    JsonPath.compile("$.it's") shouldBe Symbol("left")
    JsonPath.compile("$[?(@.'a' == 1)]") shouldBe Symbol("left")
  }

  "Dot notation" should "stop the name at logical operators without whitespaces" in {
    val json = parseJson("""[{"a": false, "b": false}, {"b": false}, {"a": null}, {"c": 1}]""")
    JsonPath.query("$[?(@.a&&@.b)]", json) should findOrderedElements(parseJson("""{"a": false, "b": false}"""))
    JsonPath.query("$[?@.a&&@.b]", json) should findOrderedElements(parseJson("""{"a": false, "b": false}"""))
    JsonPath.query("$[?(@.a||@.b)]", json) should findOrderedElements(
      parseJson("""{"a": false, "b": false}"""),
      parseJson("""{"b": false}"""),
      parseJson("""{"a": null}""")
    )
    JsonPath.query("$[?(@.a&&@.a!=null)]", json) should findOrderedElements(parseJson("""{"a": false, "b": false}"""))
    JsonPath.query("$[?(@.c||$.x)]", json) should findOrderedElements(parseJson("""{"c": 1}"""))
  }

  it should "reject names with logical operators or commas" in {
    JsonPath.compile("$.a&b") shouldBe Symbol("left")
    JsonPath.compile("$.a|b") shouldBe Symbol("left")
    JsonPath.compile("$.a,b") shouldBe Symbol("left")
    JsonPath.query("$[?@.a,?@.b]", parseJson("""[{"a": 1}, {"b": 2}]""")) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"b": 2}"""))
  }

  "Whitespace" should "be rejected at the beginning and at the end of the expression" in {
    val error = Left(JPError("Whitespace isn't allowed at the beginning or at the end of JsonPath expressions"))
    JsonPath.compile(" $.a") shouldBe error
    JsonPath.compile("$.a ") shouldBe error
    JsonPath.compile("$.a\n") shouldBe error
    JsonPath.compile("\t$") shouldBe error
  }

  it should "be rejected after . and .." in {
    JsonPath.compile("$. a") shouldBe Left(JPError("Whitespace isn't allowed after `.`"))
    JsonPath.compile("$.\na") shouldBe Left(JPError("Whitespace isn't allowed after `.`"))
    JsonPath.compile("$.. a") shouldBe Left(JPError("Whitespace isn't allowed after `..`"))
    JsonPath.compile("$.. ['a']") shouldBe Left(JPError("Whitespace isn't allowed after `..`"))
    JsonPath.compile("$.. [?@.a]") shouldBe Left(JPError("Whitespace isn't allowed after `..`"))
    JsonPath.compile("$[?@. a]") shouldBe Left(JPError("Whitespace isn't allowed after `.`"))
  }

  it should "be allowed between segments and inside brackets" in {
    val json = parseJson("""{"a": {"b": [1, 2]}}""")
    JsonPath.query("$ .a \t['b'] [ 0 , 1 ]", json) should findOrderedElements(int(1), int(2))
    JsonPath.query("$..b ..[ 0 ]", json) should findOrderedElements(int(1))
    JsonPath.query("$.a[?( @.b [0] == 1 )]", json) should findOrderedElements(parseJson("""{"b": [1, 2]}"""))
  }

  it should "still accept names starting with @ or $" in {
    val json = parseJson("""{"@type": "Person", "$ref": "#/a"}""")
    JsonPath.query("$.@type", json) should findOrderedElements(text("Person"))
    JsonPath.query("$.$ref", json) should findOrderedElements(text("#/a"))
  }

  "Multi-fields accessors" should "be interpreted correctly" in {
    val json = parseJson("""{"menu":{"year":2013,"file":"open","options":[{"bold":true},{"font":"helvetica"},{"size":3}]}}""")
    JsonPath.query("$.menu['file','year']", json) should findElements(text("open"), int(2013))
    JsonPath.query("$..options['foo','bar']", json) should findElements()
    JsonPath.query("$..options[*]['bold','size']", json) should findOrderedElements(bool(true), int(3))
  }

  private val ten = parseJson("[1,2,3,4,5,6,7,8,9,10]")

  "Large integers" should "be supported in indexes and slices up to the I-JSON range" in {
    val json = parseJson("[0, 1, 2, 3]")
    JsonPath.query("$[99999999999]", json) should findOrderedElements()
    JsonPath.query("$[-99999999999]", json) should findOrderedElements()
    JsonPath.query("$[9007199254740991]", json) should findOrderedElements()
    JsonPath.query("$[1:99999999999]", json) should findOrderedElements(int(1), int(2), int(3))
    JsonPath.query("$[-99999999999:2]", json) should findOrderedElements(int(0), int(1))
    JsonPath.query("$[::9007199254740991]", json) should findOrderedElements(int(0))
    JsonPath.query("$[::-9007199254740991]", json) should findOrderedElements(int(3))
    JsonPath.query("$[99999999999:-99999999999:-1]", json) should findOrderedElements(int(3), int(2), int(1), int(0))
  }

  they should "be rejected in indexes and slices beyond the I-JSON range" in {
    JsonPath.compile("$[9007199254740992]") shouldBe Left(JPError("Integer 9007199254740992 is out of the [-(2^53)+1, (2^53)-1] range"))
    JsonPath.compile("$[-9007199254740992:]") shouldBe Symbol("left")
    JsonPath.compile("$[99999999999999999999]") shouldBe Symbol("left")
  }

  "Number literals" should "reject leading zeros and dots without digits after them" in {
    JsonPath.compile("$[?@.a == 01]") shouldBe Left(JPError("Number 01 is invalid, numbers can't have leading zeros, and must have digits after the dot"))
    JsonPath.compile("$[?@.a == 00]") shouldBe Symbol("left")
    JsonPath.compile("$[?@.a == -01.5]") shouldBe Symbol("left")
    JsonPath.compile("$[?@.a == 1.]") shouldBe Symbol("left")
    JsonPath.compile("$[?@.a == 1.e1]") shouldBe Symbol("left")
    JsonPath.compile("$[?1. == @.a]") shouldBe Symbol("left")
  }

  they should "accept -0, fractions and exponents" in {
    val json = parseJson("""[{"a": 0}, {"a": 0.5}, {"a": 100}]""")
    JsonPath.query("$[?@.a == -0]", json) should findOrderedElements(parseJson("""{"a": 0}"""))
    JsonPath.query("$[?@.a == 0.50]", json) should findOrderedElements(parseJson("""{"a": 0.5}"""))
    JsonPath.query("$[?@.a == 1e2]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
    JsonPath.query("$[?@.a == 1.0E+2]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
  }

  "Indexes and slice bounds" should "reject leading zeros and -0" in {
    JsonPath.compile("$[01]") shouldBe Left(JPError("Integer 01 is invalid, integers can't have leading zeros or be -0"))
    JsonPath.compile("$[-0]") shouldBe Left(JPError("Integer -0 is invalid, integers can't have leading zeros or be -0"))
    JsonPath.compile("$[-01:]") shouldBe Symbol("left")
    JsonPath.compile("$[:00]") shouldBe Symbol("left")
    JsonPath.compile("$[::-0]") shouldBe Symbol("left")
    JsonPath.compile("$[0,01]") shouldBe Symbol("left")
    JsonPath.compile("$..[01]") shouldBe Symbol("left")
    JsonPath.compile("$[0, -10, 10:-10:2]") shouldBe Symbol("right")
  }

  they should "be supported in filters" in {
    val json = parseJson("""[{"a": 99999999999999999999}, {"a": 1}]""")
    JsonPath.query("$[?(@.a == 99999999999999999999)]", json) should findOrderedElements(parseJson("""{"a": 99999999999999999999}"""))
    JsonPath.query("$[?(@.a < 99999999999999999999)]", json) should findOrderedElements(parseJson("""{"a": 1}"""))
  }

  "Array field slicing" should "select nothing when the step is 0" in {
    val json = parseJson("[0, 1, 2, 3]")
    JsonPath.query("$[1:3:0]", json) should findOrderedElements()
    JsonPath.query("$[::0]", json) should findOrderedElements()
  }

  it should "work with random accessors" in {
    JsonPath.query("$[0]", goessnerJson) should findElements()
    JsonPath.query("$[0]", ten) should findOrderedElements(int(1))
    JsonPath.query("$[-1]", ten) should findOrderedElements(int(10))
    JsonPath.query("$[9]", ten) should findOrderedElements(int(10))
    JsonPath.query("$[2,7]", ten) should findOrderedElements(int(3), int(8))
    JsonPath.query("$[2,-7]", ten) should findOrderedElements(int(3), int(4))
    JsonPath.query("$[2,45]", ten) should findOrderedElements(int(3))
  }

  it should "work when the slice operator has one separator" in {
    JsonPath.query("$[:-1]", goessnerJson) should findElements()
    JsonPath.query("$[:]", ten) should findOrderedElements(
      int(1),
      int(2),
      int(3),
      int(4),
      int(5),
      int(6),
      int(7),
      int(8),
      int(9),
      int(10)
    )
    JsonPath.query("$[7:]", ten) should findOrderedElements(int(8), int(9), int(10))
    JsonPath.query("$[-2:]", ten) should findOrderedElements(int(9), int(10))
    JsonPath.query("$[:3]", ten) should findOrderedElements(int(1), int(2), int(3))
    JsonPath.query("$[:-7]", ten) should findOrderedElements(int(1), int(2), int(3))
    JsonPath.query("$[3:6]", ten) should findOrderedElements(int(4), int(5), int(6))
    JsonPath.query("$[-5:-2]", ten) should findOrderedElements(int(6), int(7), int(8))
  }

  it should "work when the slice operator has two separators" in {
    JsonPath.query("$[:6:2]", ten) should findOrderedElements(int(1), int(3), int(5))
    JsonPath.query("$[1:9:3]", ten) should findOrderedElements(int(2), int(5), int(8))
    JsonPath.query("$[:5:-1]", ten) should findOrderedElements(int(10), int(9), int(8), int(7))
    JsonPath.query("$[:-4:-1]", ten) should findOrderedElements(int(10), int(9), int(8))
    JsonPath.query("$[3::-1]", ten) should findOrderedElements(int(4), int(3), int(2), int(1))
    JsonPath.query("$[-8::-1]", ten) should findOrderedElements(int(3), int(2), int(1))
  }

  "Filters" should "be applied on array children and pick all matching ones" in {
    val json = parseJson("""[{"foo":1},{"foo":2},{"bar":3}]""")

    val expected1 = mapper.getNodeFactory.objectNode
    expected1.put("foo", 1)
    val expected2 = mapper.getNodeFactory.objectNode
    expected2.put("foo", 2)

    JsonPath.query("$[?(@.foo)]", json) should findOrderedElements(expected1, expected2)
  }

  it should "work with a deep subquery" in {
    val json2 = parseJson("""{"all":[{"foo":{"bar":1,"baz":2}},{"foo":3}]}""")
    JsonPath.query("$.all[?(@.foo.bar)]", json2) should findElements(parseJson("""{"foo":{"bar":1,"baz":2}}"""))
  }

  it should "pick only proper node" in {
    val json3 = parseJson("""{ "foo":{"bar":1, "baz":2}, "second":{"bar":3} }""")
    JsonPath.query("$..[?(@.baz)]", json3) should findElements(parseJson("""{"bar":1,"baz":2}"""))
  }

  it should "return only one result with object nested in object 1" in {
    JsonPath.query("""$..state..[?(@.text == "(20)")].text""", parseJson(searches)) should findOrderedElements(text("(20)"))
  }

  it should "return only one result with object nested in object 2" in {
    JsonPath.query("""$..[?(@.text == "(20)")].text""", parseJson(searches)) should findOrderedElements(text("(20)"))
  }

  it should "work with some boolean operators" in {
    val oneToFive = parseJson("[1,2,3,4,5]")
    JsonPath.query("$[?(@ > 3)]", oneToFive) should findOrderedElements(int(4), int(5))
    JsonPath.query("$[?(@ == 3)]", oneToFive) should findOrderedElements(int(3))

    val json = parseJson("""[{"foo":"a"},{"foo":"b"},{"bar":"c"}]""")

    val expected = mapper.getNodeFactory.objectNode
    expected.put("foo", "a")

    JsonPath.query("$[?(@.foo=='a' )]", json) should findOrderedElements(expected)
  }

  it should "work with non-alphanumeric values" in {
    val json = parseJson("""{ "a":[{ "a":5, "@":2, "$":5 },
            						              { "a":6, "@":3, "$":4 },
            						              { "a":7, "@":4, "$":5 }
            						             ]}""")
    JsonPath.query("""$.a[?(@['@']==3)]""", json) should findElements(parseJson("""{"a":6,"@":3,"$":4}"""))
    JsonPath.query("""$.a[?(@['$']!=5)]""", json) should findElements(parseJson("""{"a":6,"@":3,"$":4}"""))
  }

  it should "work with some predefined comparison operators" in {
    val oneToSeven = parseJson("[1,2,3,4,5,6,7]")
    JsonPath.query("$[0][?(@>1)]", oneToSeven) should findElements()
    JsonPath.query("$[?( @>1 && @<=4 )]", oneToSeven) should findOrderedElements(int(2), int(3), int(4))
    JsonPath.query("$[?( @>6 && @<2 || @==3 || @<=4 && @>=4 )]", oneToSeven) should findOrderedElements(int(3), int(4))
    JsonPath.query("$[?( @==7 || @<=4 && @>1)]", oneToSeven) should findOrderedElements(int(2), int(3), int(4), int(7))
    JsonPath.query("$[?( @==1 || @>4 )]", oneToSeven) should findOrderedElements(int(1), int(5), int(6), int(7))
  }

  it should "support reference to the root-node" in {
    val authors = """[{"pseudo":"Tolkien","name": "J. R. R. Tolkien"},{"pseudo":"Hugo","name":"Victor Hugo"}]"""
    val library = parseJson(s"""{"book":$allBooks,"authors":$authors}""")

    JsonPath.query("""$.authors[?(@.pseudo=='Tolkien')].name""", library) should findElements(text("J. R. R. Tolkien"))

    JsonPath.query("""$.book[?(@.author==$.authors[?(@.pseudo=='Tolkien')].name)].title""", library) should findElements(text("The Lord of the Rings"))
    JsonPath.query("""$.book[?(@.author==$.authors[?(@.pseudo=='Hugo')].name)].title""", library) should findElements()
  }

  it should "honor current object" in {
    JsonPath.query("""$..vegetable[?(@.color=='green')].name""", parseJson(veggies)) should findOrderedElements(text("peas"))
  }

  it should "not mess up with node with the same name at different depths in the hierarchy" in {
    val json = """{"foo":{"nico":{"nico":42}}}"""
    JsonPath.query("""$..foo[?(@.nico)]""", parseJson(json)) should findElements(parseJson("""{"nico":{"nico":42}}}"""))
  }

  "Comparisons with a sub query that selects nothing" should "only be equal to another sub query that selects nothing" in {
    val json = parseJson("""[{"a": 1}, {"b": 2}, {"a": 1, "b": 1}]""")
    JsonPath.query("$[?(@.a != 1)]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(1 != @.a)]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(@.a == 1)]", json) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"a": 1, "b": 1}"""))
    JsonPath.query("$[?(@.a == @.b)]", json) should findOrderedElements(parseJson("""{"a": 1, "b": 1}"""))
    JsonPath.query("$[?(@.c == @.d)]", json) should findOrderedElements(
      parseJson("""{"a": 1}"""),
      parseJson("""{"b": 2}"""),
      parseJson("""{"a": 1, "b": 1}""")
    )
    JsonPath.query("$[?(@.c != @.d)]", json) should findOrderedElements()
    JsonPath.query("$[?(@.c <= @.d)]", json) should findOrderedElements(
      parseJson("""{"a": 1}"""),
      parseJson("""{"b": 2}"""),
      parseJson("""{"a": 1, "b": 1}""")
    )
    JsonPath.query("$[?(@.c < @.d)]", json) should findOrderedElements()
    JsonPath.query("$[?(@.a < 2)]", json) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"a": 1, "b": 1}"""))
    JsonPath.query("$[?(@.a >= 0)]", json) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"a": 1, "b": 1}"""))
    JsonPath.query("$[?(@.a == null)]", json) should findOrderedElements()
    JsonPath.query("$[?(@.a != null)]", json) should findOrderedElements(
      parseJson("""{"a": 1}"""),
      parseJson("""{"b": 2}"""),
      parseJson("""{"a": 1, "b": 1}""")
    )
  }

  "Logical expressions" should "support negating an existence test" in {
    val json = parseJson("""[{"a": 1}, {"b": 2}, {"a": null}]""")
    JsonPath.query("$[?(!@.a)]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(!@.a && @.b == 2)]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(@.b == 2 && !@.a)]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$..book[?(!@.isbn)].title", goessnerJson) should findOrderedElements(text("Sayings of the Century"), text("Sword of Honour"))
  }

  they should "support parentheses" in {
    val json = parseJson("""[{"a": 1, "c": 1}, {"b": 2}, {"a": 1}, {"c": 1}]""")
    JsonPath.query("$[?((@.a == 1 || @.b == 2) && @.c)]", json) should findOrderedElements(parseJson("""{"a": 1, "c": 1}"""))
    JsonPath.query("$[?(@.c && (@.a == 1 || @.b == 2))]", json) should findOrderedElements(parseJson("""{"a": 1, "c": 1}"""))
    JsonPath.query("$[?(((@.a == 1)))]", json) should findOrderedElements(parseJson("""{"a": 1, "c": 1}"""), parseJson("""{"a": 1}"""))
    JsonPath.query("$[?( ( @.b ) )]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
  }

  they should "support negating a parenthesized expression" in {
    val json = parseJson("""[{"a": 1, "c": 1}, {"b": 2}, {"a": 1}, {"c": 1}]""")
    JsonPath.query("$[?(!(@.a == 1 || @.b == 2))]", json) should findOrderedElements(parseJson("""{"c": 1}"""))
    JsonPath.query("$[?(@.a == 1 && !(@.c))]", json) should findOrderedElements(parseJson("""{"a": 1}"""))
    JsonPath.query("$[?(!(!@.a))]", json) should findOrderedElements(parseJson("""{"a": 1, "c": 1}"""), parseJson("""{"a": 1}"""))
  }

  they should "give precedence to && over ||" in {
    val json = parseJson("""[{"a": 1}, {"b": 2}, {"b": 2, "c": 3}, {"c": 3}, {"d": 4}]""")
    JsonPath.query("$[?(@.a == 1 || @.b == 2 && @.c == 3)]", json) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"b": 2, "c": 3}"""))
    JsonPath.query("$[?(@.b == 2 && @.c == 3 || @.a == 1)]", json) should findOrderedElements(parseJson("""{"a": 1}"""), parseJson("""{"b": 2, "c": 3}"""))
    JsonPath.query("$[?(@.b && @.c && @.c == 3 || @.d)]", json) should findOrderedElements(parseJson("""{"b": 2, "c": 3}"""), parseJson("""{"d": 4}"""))
    JsonPath.query("$[?(@.a || @.d || @.b && @.c)]", json) should findOrderedElements(
      parseJson("""{"a": 1}"""),
      parseJson("""{"b": 2, "c": 3}"""),
      parseJson("""{"d": 4}""")
    )
  }

  they should "not require parentheses around the whole expression" in {
    val json = parseJson("""[{"a": 1, "b": 2}, {"a": 1}, {"b": 2}]""")
    JsonPath.query("$[?@.a]", json) should findOrderedElements(parseJson("""{"a": 1, "b": 2}"""), parseJson("""{"a": 1}"""))
    JsonPath.query("$[?@.a == 1 && @.b]", json) should findOrderedElements(parseJson("""{"a": 1, "b": 2}"""))
    JsonPath.query("$[?!@.a]", json) should findOrderedElements(parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(@.a) && (@.b)]", json) should findOrderedElements(parseJson("""{"a": 1, "b": 2}"""))
  }

  they should "reject negating a comparison without parentheses" in {
    JsonPath.compile("$[?(!@.a == 1)]") shouldBe Symbol("left")
    JsonPath.compile("$[?(!1 == @.a)]") shouldBe Symbol("left")
  }

  they should "reject unbalanced parentheses" in {
    JsonPath.compile("$[?((@.a)]") shouldBe Symbol("left")
    JsonPath.compile("$[?(@.a))]") shouldBe Symbol("left")
    JsonPath.compile("$[?()]") shouldBe Symbol("left")
  }

  "Number literals" should "support exponents" in {
    val json = parseJson("""[{"a": 100}, {"a": 0.15}, {"a": -100}, {"a": 30000000000}]""")
    JsonPath.query("$[?(@.a == 1e2)]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
    JsonPath.query("$[?(@.a == 1E2)]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
    JsonPath.query("$[?(@.a == 1e+2)]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
    JsonPath.query("$[?(@.a == 1.5e-1)]", json) should findOrderedElements(parseJson("""{"a": 0.15}"""))
    JsonPath.query("$[?(@.a == -1e2)]", json) should findOrderedElements(parseJson("""{"a": -100}"""))
    JsonPath.query("$[?(@.a > 2e10)]", json) should findOrderedElements(parseJson("""{"a": 30000000000}"""))
    JsonPath.query("$[?(1e2 == @.a)]", json) should findOrderedElements(parseJson("""{"a": 100}"""))
  }

  "Comparisons" should "reject queries that may select more than one node" in {
    val error = Left(
      JPError(
        "Queries with wildcards, slices, unions or descendant segments may select several nodes and can't be compared. " +
          "To test if any of the nodes matches, use a filter in an existence test instead, eg `@.tags[?(@ == 'x')]` instead of `@.tags[*] == 'x'`"
      )
    )
    JsonPath.compile("$[?(@.a[*] == 2)]") shouldBe error
    JsonPath.compile("$[?(2 == @.a[*])]") shouldBe error
    JsonPath.compile("$[?(@.a == @.b.*)]") shouldBe error
    JsonPath.compile("$[?(@..a == 2)]") shouldBe error
    JsonPath.compile("$[?(@.a[0:2] == 2)]") shouldBe error
    JsonPath.compile("$[?(@.a[0,1] == 2)]") shouldBe error
    JsonPath.compile("$[?(@['a','b'] == 2)]") shouldBe error
    JsonPath.compile("$[?(@['a',0] == 2)]") shouldBe error
    JsonPath.compile("$[?(@.a == 1 && $..b == 2)]") shouldBe error
    JsonPath.compile("$[?(@.a == $..[?(@.b)].c)]") shouldBe error
  }

  they should "suggest an existence test with a filter instead, to test if any of the nodes matches" in {
    JsonPath.query("$[?(@.tags[?(@ == 'x')])]", parseJson("""[{"tags": ["y", "x"]}, {"tags": ["y"]}]""")) should findOrderedElements(
      parseJson("""{"tags": ["y", "x"]}""")
    )
  }

  // beyond RFC 9535, which rejects filters in comparisons
  they should "accept queries with filters, comparing the first node they select" in {
    val json = parseJson("""{"items": [{"id": 1, "name": "foo"}, {"id": 2, "name": "bar"}], "orders": [{"item": 2}, {"item": 1}]}""")
    JsonPath.query("$.orders[?(@.item == $.items[?(@.name == 'foo')].id)]", json) should findOrderedElements(parseJson("""{"item": 1}"""))
    JsonPath.query("$.orders[?($.items[?(@.name == 'bar')].id == @.item)]", json) should findOrderedElements(parseJson("""{"item": 2}"""))
    JsonPath.query("$.orders[?(@.item == $.items[?(@.id > 0)].id)]", json) should findOrderedElements(parseJson("""{"item": 1}"""))
  }

  they should "accept queries made of names and single indexes" in {
    val json = parseJson("""[{"a": [{"b": 1}]}, {"a": [{"b": 2}]}]""")
    JsonPath.query("$[?(@.a[0].b == 1)]", json) should findOrderedElements(parseJson("""{"a": [{"b": 1}]}"""))
    JsonPath.query("$[?(@['a'][-1]['b'] == 2)]", json) should findOrderedElements(parseJson("""{"a": [{"b": 2}]}"""))
    JsonPath.query("$[?(@.a[0].b == $[0].a[0].b)]", json) should findOrderedElements(parseJson("""{"a": [{"b": 1}]}"""))
  }

  they should "still accept any query in an existence test" in {
    JsonPath.query("$[?(@.a[*])]", parseJson("""[{"a": [1]}, {"a": []}]""")) should findOrderedElements(parseJson("""{"a": [1]}"""))
  }

  // deviates from RFC 9535 on purpose, see JsonPathWalker.applyFilter
  "Filters applied to an object" should "test the object itself" in {
    val json = parseJson("""{"data": {"status": "OK", "id": 1}, "error": {"status": "KO", "id": 2}}""")
    JsonPath.query("$.data[?(@.status == 'OK')].id", json) should findOrderedElements(int(1))
    JsonPath.query("$.error[?(@.status == 'OK')].id", json) should findOrderedElements()
    JsonPath.query("$.store.bicycle[?(@.color == 'red')].price", goessnerJson) should findOrderedElements(double(19.95))
  }

  they should "not test the member values of the object" in {
    val json = parseJson("""{"users": {"u1": {"age": 30}, "u2": {"age": 12}}}""")
    JsonPath.query("$.users[?(@.age > 18)]", json) should findOrderedElements()
    JsonPath.query("$.store[?(@.price)]", goessnerJson) should findOrderedElements()
  }

  they should "be applied to the member values of an object with the wildcard" in {
    val json = parseJson("""{"users": {"u1": {"age": 30}, "u2": {"age": 12}}}""")
    JsonPath.query("$.users.*[?(@.age > 18)]", json) should findOrderedElements(parseJson("""{"age": 30}"""))
    JsonPath.query("$.users[*][?(@.age > 18)]", json) should findOrderedElements(parseJson("""{"age": 30}"""))
  }

  // deviates from RFC 9535 on purpose, see RecursiveDataIterator
  "Filters applied with the descendant segment" should "test each object once, including the one they're applied to" in {
    JsonPath.query("$..[?(@.a)]", parseJson("""{"a": 1}""")) should findOrderedElements(parseJson("""{"a": 1}"""))
    JsonPath.query("$..[?(@.b)]", parseJson("""{"a": {"b": 1}, "c": [{"b": 2}]}""")) should findOrderedElements(
      parseJson("""{"b": 1}"""),
      parseJson("""{"b": 2}""")
    )
  }

  they should "not test arrays" in {
    JsonPath.query("$..[?(@[0] == 1)]", parseJson("[[1], [2]]")) should findOrderedElements()
  }

  "Comparisons with <= and >=" should "be true for equal values that aren't ordered" in {
    val json = parseJson("""[{"a": null}, {"a": true}, {"a": false}, {"a": 1}]""")
    JsonPath.query("$[?(@.a <= null)]", json) should findOrderedElements(parseJson("""{"a": null}"""))
    JsonPath.query("$[?(@.a >= null)]", json) should findOrderedElements(parseJson("""{"a": null}"""))
    JsonPath.query("$[?(@.a <= true)]", json) should findOrderedElements(parseJson("""{"a": true}"""))
    JsonPath.query("$[?(@.a >= false)]", json) should findOrderedElements(parseJson("""{"a": false}"""))
  }

  "Comparisons with < and >" should "only order numbers and strings" in {
    val json = parseJson("""[{"a": true}, {"a": false}]""")
    JsonPath.query("$[?(@.a > false)]", json) should findOrderedElements()
    JsonPath.query("$[?(@.a < true)]", json) should findOrderedElements()
  }

  "Comparisons of arrays and objects" should "compare their content" in {
    val json = parseJson("""[
      {"a": [1, [2, {"x": true}]], "b": [1, [2, {"x": true}]]},
      {"a": [1, 2], "b": [2, 1]},
      {"a": [1], "b": [1, 1]},
      {"a": {"x": 1, "y": {"z": null}}, "b": {"y": {"z": null}, "x": 1}},
      {"a": {"x": 1}, "b": {"x": 1, "y": 2}},
      {"a": {"x": 1}, "b": {"y": 1}},
      {"a": {}, "b": {}},
      {"a": [], "b": {}},
      {"a": [1.0], "b": [1]}
    ]""")
    JsonPath.query("$[?(@.a == @.b)]", json) should findOrderedElements(
      parseJson("""{"a": [1, [2, {"x": true}]], "b": [1, [2, {"x": true}]]}"""),
      parseJson("""{"a": {"x": 1, "y": {"z": null}}, "b": {"y": {"z": null}, "x": 1}}"""),
      parseJson("""{"a": {}, "b": {}}"""),
      parseJson("""{"a": [1.0], "b": [1]}""")
    )
    JsonPath.query("$[?(@.a != @.b)]", json) should findOrderedElements(
      parseJson("""{"a": [1, 2], "b": [2, 1]}"""),
      parseJson("""{"a": [1], "b": [1, 1]}"""),
      parseJson("""{"a": {"x": 1}, "b": {"x": 1, "y": 2}}"""),
      parseJson("""{"a": {"x": 1}, "b": {"y": 1}}"""),
      parseJson("""{"a": [], "b": {}}""")
    )
  }

  they should "not order arrays and objects" in {
    val json = parseJson("""[{"a": [1], "b": [1]}, {"a": {"x": 1}, "b": {"x": 1}}]""")
    JsonPath.query("$[?(@.a < @.b)]", json) should findOrderedElements()
    JsonPath.query("$[?(@.a <= @.b)]", json) should findOrderedElements(parseJson("""{"a": [1], "b": [1]}"""), parseJson("""{"a": {"x": 1}, "b": {"x": 1}}"""))
  }

  they should "compare with the root" in {
    val json = parseJson("""[1, null, true, {"a": "b"}, [false]]""")
    JsonPath.query("$[?(@ == @)]", json) should findOrderedElements(int(1), nullNode, bool(true), parseJson("""{"a": "b"}"""), parseJson("[false]"))
    JsonPath.query("$[?($ == $)]", json) should findOrderedElements(int(1), nullNode, bool(true), parseJson("""{"a": "b"}"""), parseJson("[false]"))
  }

  "length()" should "return the length of strings in Unicode characters, and the size of arrays and objects" in {
    val json = parseJson("""["ab", "😀", [1, 2], {"a": 1, "b": 2}, 22, true, null]""")
    JsonPath.query("$[?length(@) == 2]", json) should findOrderedElements(text("ab"), parseJson("[1, 2]"), parseJson("""{"a": 1, "b": 2}"""))
    JsonPath.query("$[?length(@) == 1]", json) should findOrderedElements(text("😀"))
  }

  it should "return nothing for other values and missing nodes" in {
    val json = parseJson("""[{"a": 1}, {"a": "x"}, {"b": "y"}]""")
    JsonPath.query("$[?length(@.a) == length(@.b)]", json) should findOrderedElements(parseJson("""{"a": 1}"""))
  }

  it should "take literals and the result of other functions" in {
    val json = parseJson("""[{"a": "x"}, {"a": "xyz"}]""")
    JsonPath.query("$[?length(@.a) == length('abc')]", json) should findOrderedElements(parseJson("""{"a": "xyz"}"""))
    JsonPath.query("$[?length(value(@.a)) == 1]", json) should findOrderedElements(parseJson("""{"a": "x"}"""))
  }

  "count()" should "return the number of nodes a query selects" in {
    val json = parseJson("""[{"tags": ["a", "b"]}, {"tags": ["a"]}, {}]""")
    JsonPath.query("$[?count(@.tags[*]) == 2]", json) should findOrderedElements(parseJson("""{"tags": ["a", "b"]}"""))
    JsonPath.query("$[?count(@.tags[?@ == 'a']) == 1]", json) should findOrderedElements(
      parseJson("""{"tags": ["a", "b"]}"""),
      parseJson("""{"tags": ["a"]}""")
    )
    JsonPath.query("$[?count(@.tags) == 0]", json) should findOrderedElements(parseJson("{}"))
  }

  "value()" should "return the node a query selects, nothing if it selects none or several" in {
    val json = parseJson("""[{"tags": ["a", "b"]}, {"tags": ["a"]}, {"tags": []}]""")
    JsonPath.query("$[?value(@.tags[*]) == 'a']", json) should findOrderedElements(parseJson("""{"tags": ["a"]}"""))
    JsonPath.query("$[?value(@.tags[*]) == value(@.missing)]", json) should findOrderedElements(
      parseJson("""{"tags": ["a", "b"]}"""),
      parseJson("""{"tags": []}""")
    )
  }

  "match()" should "test if the whole string matches the regular expression" in {
    val json = parseJson("""["abc", "xabc", "abcx", 1]""")
    JsonPath.query("$[?match(@, 'a.c')]", json) should findOrderedElements(text("abc"))
    JsonPath.query("$[?!match(@, 'a.c')]", json) should findOrderedElements(text("xabc"), text("abcx"), int(1))
    JsonPath.query("$[?(match(@, 'x.*') || match(@, '.*x'))]", json) should findOrderedElements(text("xabc"), text("abcx"))
  }

  it should "take a regular expression from the document" in {
    val json = parseJson("""{"regex": "a.c", "values": ["abc", "xabc"]}""")
    JsonPath.query("$.values[?match(@, $.regex)]", json) should findOrderedElements(text("abc"))
  }

  it should "be false if the subject or the regular expression isn't a string, or if the regular expression is invalid" in {
    val json = parseJson("""[{"a": "abc", "r": 1}, {"a": 1, "r": "1"}, {"a": "a1", "r": "a\\d"}, {"a": "aa", "r": "a{2,1}"}]""")
    JsonPath.query("$[?match(@.a, @.r)]", json) should findOrderedElements()
    JsonPath.query("$[?match(@, 'a(?=b)')]", parseJson("""["ab"]""")) should findOrderedElements()
  }

  it should "not match line terminators with ." in {
    JsonPath.query("$[?match(@, 'a.b')]", parseJson("""["a\nb", "a\rb", "a\u2028b"]""")) should findOrderedElements(text("a\u2028b"))
  }

  "search()" should "test if a part of the string matches the regular expression" in {
    val json = parseJson("""["abc", "xabcx", "ab", 1]""")
    JsonPath.query("$[?search(@, 'b.')]", json) should findOrderedElements(text("abc"), text("xabcx"))
    JsonPath.query("$[?search(@, '^ab')]", json) should findOrderedElements(text("abc"), text("ab"))
    JsonPath.query("$[?search(@, 'b$')]", parseJson("""["ab", "ab\n"]""")) should findOrderedElements(text("ab"))
  }

  "Functions" should "be rejected when their result is used where a logical value or a value is expected" in {
    JsonPath.compile("$[?length(@.a)]") shouldBe Left(JPError("The result of length() must be compared"))
    JsonPath.compile("$[?!count(@.a)]") shouldBe Left(JPError("The result of count() must be compared"))
    JsonPath.compile("$[?match(@.a, 'a') == true]") shouldBe Left(JPError("The result of match() can't be compared"))
    JsonPath.compile("$[?1 == search(@.a, 'a')]") shouldBe Left(JPError("The result of search() can't be compared"))
    JsonPath.compile("$[?length(match(@.a, 'a')) == 1]") shouldBe Left(
      JPError("The arguments of length() must be literals, queries that select at most one node, or the result of length(), count() or value()")
    )
  }

  they should "be rejected with arguments of the wrong type" in {
    JsonPath.compile("$[?length(@.*) == 1]") shouldBe Left(
      JPError("The arguments of length() must be literals, queries that select at most one node, or the result of length(), count() or value()")
    )
    JsonPath.compile("$[?match(@.a, @.*)]") shouldBe Left(
      JPError("The arguments of match() must be literals, queries that select at most one node, or the result of length(), count() or value()")
    )
    JsonPath.compile("$[?count(1) == 1]") shouldBe Left(JPError("The argument of count() must be a query"))
    JsonPath.compile("$[?value(length(@.a)) == 1]") shouldBe Left(JPError("The argument of value() must be a query"))
  }

  they should "be rejected with the wrong number of arguments" in {
    JsonPath.compile("$[?length() == 1]") shouldBe Left(JPError("length() takes 1 argument"))
    JsonPath.compile("$[?count(@.a, @.b) == 1]") shouldBe Left(JPError("count() takes 1 argument"))
    JsonPath.compile("$[?match(@.a)]") shouldBe Left(JPError("match() takes 2 arguments"))
  }

  they should "be rejected when unknown" in {
    JsonPath.compile("$[?foo(@.a)]") shouldBe Left(
      JPError("Unknown function foo(), the supported functions are length(), count(), match(), search() and value()")
    )
  }

  they should "not allow whitespace between the name and the opening parenthesis" in {
    JsonPath.compile("$[?count (@.a) == 1]") shouldBe Symbol("left")
    JsonPath.compile("$[?count( @.a ) == 1]") shouldBe Symbol("right")
  }

  // beyond RFC 9535, as in comparisons
  they should "accept queries with filters as values, using the first node they select" in {
    val json = parseJson("""{"items": [{"id": 1, "name": "foo"}, {"id": 2, "name": "quux"}], "names": ["bar", "quuz"]}""")
    JsonPath.query("$.names[?length(@) == length($.items[?(@.id == 2)].name)]", json) should findOrderedElements(text("quuz"))
  }

  "`null` elements" should "be correctly handled" in {
    //    val fooNull = parseJson("""{"foo":null}""")
    //    JsonPath.query("$.foo", fooNull) should findElements(NullNode.instance)
    //    JsonPath.query("$.foo.bar", fooNull) should findElements()

    val arrayWithNull = parseJson("""{"foo":[1,null,3,"woot"]}""")
    JsonPath.query("$.foo[?(@==null)]", arrayWithNull) should findElements(NullNode.instance)
    //    JsonPath.query("$.foo[?(@>=null)]", arrayWithNull) should findElements()
    //    JsonPath.query("$.foo[?(@>=0.5)]", arrayWithNull) should findOrderedElements(int(1), int(3))
  }

  "empty String value" should "be correctly handled" in {
    val emptyStringValue = parseJson("""[{"foo": "bar", "baz": ""}]""")
    JsonPath.query("$[?(@.baz == '')].foo", emptyStringValue) should findElements(text("bar"))
  }

  /// Goessner reference examples ///////////////////////////////////////////

  "Goessner examples" should "work with finding all the authors" in {
    JsonPath.query("$.store.book[*].author", goessnerJson) should findOrderedElements(
      text("Nigel Rees"),
      text("Evelyn Waugh"),
      text("Herman Melville"),
      text("J. R. R. Tolkien")
    )
    JsonPath.query("$..author", goessnerJson) should findOrderedElements(
      text("Nigel Rees"),
      text("Evelyn Waugh"),
      text("Herman Melville"),
      text("J. R. R. Tolkien")
    )
  }

  it should "work with getting the whole store" in {
    JsonPath.query("$..book.*", goessnerJson) should findOrderedElements(parseJson(book1), parseJson(book2), parseJson(book3), parseJson(book4))
    JsonPath.query("$.store.*", goessnerJson) should findOrderedElements(parseJson(allBooks), parseJson(bicycle))
  }

  it should "work with getting all prices" in {
    JsonPath.query("$.store..price", goessnerJson) should findOrderedElements(
      double(8.95),
      double(12.99),
      double(8.99),
      double(22.99),
      double(19.95)
    )
  }

  it should "work with getting books by indices" in {
    JsonPath.query("$..book[2]", goessnerJson) should findOrderedElements(parseJson(book3))
    JsonPath.query("$..book[-1:]", goessnerJson) should findOrderedElements(parseJson(book4))
    JsonPath.query("$..book[0,1]", goessnerJson) should findOrderedElements(parseJson(book1), parseJson(book2))
    JsonPath.query("$..book[:2]", goessnerJson) should findOrderedElements(parseJson(book1), parseJson(book2))
  }

  it should "allow to get everything" in {
    JsonPath.query("$..*", goessnerJson) should findElements(
      parseJson(allStore),
      parseJson(bicycle),
      text("red"),
      double(19.95),
      parseJson(allBooks),
      parseJson(book1),
      parseJson(book2),
      parseJson(book3),
      parseJson(book4),
      text("Nigel Rees"),
      text("Sayings of the Century"),
      text("reference"),
      double(8.95),
      text("Evelyn Waugh"),
      text("Sword of Honour"),
      text("fiction"),
      double(12.99),
      text("Herman Melville"),
      text("Moby Dick"),
      text("fiction"),
      double(8.99),
      text("0-553-21311-3"),
      text("J. R. R. Tolkien"),
      text("The Lord of the Rings"),
      text("fiction"),
      double(22.99),
      text("0-395-19395-8")
    )
  }

  it should "work with subscript filters" in {
    JsonPath.query("$..book[?(@.isbn)]", goessnerJson) should findOrderedElements(
      parseJson(book3),
      parseJson(book4)
    )
    JsonPath.query("$..book[?(@.isbn)].title", goessnerJson) should findOrderedElements(
      text("Moby Dick"),
      text("The Lord of the Rings")
    )
    JsonPath.query("$.store.book[?(@.category == 'fiction')].title", goessnerJson) should findOrderedElements(
      text("Sword of Honour"),
      text("Moby Dick"),
      text("The Lord of the Rings")
    )
    JsonPath.query("$.store.book[?(@.price < 20 && @.price > 8.96)].title", goessnerJson) should findOrderedElements(
      text("Sword of Honour"),
      text("Moby Dick")
    )
  }

  "Recursive field" should "select the nodes nested in a selected node" in {
    JsonPath.query("$..a", parseJson("""{"a": {"a": 1}}""")) should findOrderedElements(parseJson("""{"a": 1}"""), int(1))
    JsonPath.query("$..a", parseJson("""[{"a": {"b": {"a": 3}}}, {"a": 4}]""")) should findOrderedElements(
      parseJson("""{"b": {"a": 3}}"""),
      int(3),
      int(4)
    )
    JsonPath.query("$..a", parseJson("""{"a": [{"a": 1}, 2]}""")) should findOrderedElements(parseJson("""[{"a": 1}, 2]"""), int(1))
  }

  "Descendant segment with brackets" should "support a quoted name" in {
    JsonPath.query("$..['author']", goessnerJson) should findOrderedElements(
      text("Nigel Rees"),
      text("Evelyn Waugh"),
      text("Herman Melville"),
      text("J. R. R. Tolkien")
    )
    JsonPath.query("$.store..['price']", goessnerJson) should findOrderedElements(double(8.95), double(12.99), double(8.99), double(22.99), double(19.95))
    JsonPath.query("$..[\"a b\"]", parseJson("""{"x": {"a b": 1}}""")) should findOrderedElements(int(1))
  }

  it should "support several quoted names, in a single depth-first pass" in {
    JsonPath.query("$..['a','b']", parseJson("""{"a": 1, "x": {"b": 2, "a": 3}}""")) should findOrderedElements(int(1), int(2), int(3))
    JsonPath.query("$..['a','a']", parseJson("""{"a": {"a": 1}}""")) should findOrderedElements(
      parseJson("""{"a": 1}"""),
      parseJson("""{"a": 1}"""),
      int(1),
      int(1)
    )
  }

  it should "support the wildcard" in {
    JsonPath.query("$..[*]", parseJson("""{"a": {"b": 1}}""")) should findOrderedElements(parseJson("""{"b": 1}"""), int(1))
  }

  it should "support indexes, in a single depth-first pass" in {
    val json = parseJson("[[1, 2], [3]]")
    JsonPath.query("$..[0]", json) should findOrderedElements(parseJson("[1, 2]"), int(1), int(3))
    JsonPath.query("$..[-1]", json) should findOrderedElements(int(2), parseJson("[3]"), int(3))
    JsonPath.query("$..[0,1]", json) should findOrderedElements(parseJson("[1, 2]"), int(1), int(2), parseJson("[3]"), int(3))
    JsonPath.query("$..[1,0]", json) should findOrderedElements(parseJson("[1, 2]"), int(1), int(2), parseJson("[3]"), int(3))
    JsonPath.query("$..[0,0]", parseJson("[[1]]")) should findOrderedElements(parseJson("[1]"), parseJson("[1]"), int(1), int(1))
    JsonPath.query("$..[0].title", goessnerJson) should findOrderedElements(text("Sayings of the Century"))
  }

  it should "support slices" in {
    val json = parseJson("[[1, 2], [3]]")
    JsonPath.query("$..[1:]", json) should findOrderedElements(int(2), parseJson("[3]"))
    // a single depth-first pass, in document order, so the order of the slice isn't kept
    JsonPath.query("$..[::-1]", json) should findOrderedElements(parseJson("[1, 2]"), int(1), int(2), parseJson("[3]"), int(3))
    JsonPath.query("$..[0:2:0]", json) should findOrderedElements()
  }

  it should "select nothing in scalars" in {
    JsonPath.query("$..[0]", parseJson("1")) should findOrderedElements()
    JsonPath.query("$..['a']", parseJson("\"a\"")) should findOrderedElements()
  }

  "Mixed unions" should "select the nodes of each selector, in the order of the selectors" in {
    val array = parseJson("""[{"a": 1}, {"b": 2}, {"a": 3}]""")
    JsonPath.query("$[2,'a',0:2]", array) should findOrderedElements(parseJson("""{"a": 3}"""), parseJson("""{"a": 1}"""), parseJson("""{"b": 2}"""))
    JsonPath.query("$[?(@.b),0]", array) should findOrderedElements(parseJson("""{"b": 2}"""), parseJson("""{"a": 1}"""))
    JsonPath.query("$[?@.a == 3, ?@.a]", array) should findOrderedElements(parseJson("""{"a": 3}"""), parseJson("""{"a": 1}"""), parseJson("""{"a": 3}"""))
    JsonPath.query("$[*,-1]", parseJson("[1, 2]")) should findOrderedElements(int(1), int(2), int(2))
    JsonPath.query("$['b',*]", parseJson("""{"a": 1, "b": 2}""")) should findOrderedElements(int(2), int(1), int(2))
    JsonPath.query("$[0:1,1:2]", parseJson("[1, 2]")) should findOrderedElements(int(1), int(2))
  }

  they should "be followed by other segments" in {
    JsonPath.query("$[0,'a'].b", parseJson("""[{"b": 1}]""")) should findOrderedElements(int(1))
    JsonPath.query("$['a',0].b", parseJson("""{"a": {"b": 1}}""")) should findOrderedElements(int(1))
  }

  they should "be supported in existence tests" in {
    JsonPath.query("$[?@[0,'a']]", parseJson("""[[1], {"a": 1}, {"b": 1}, []]""")) should findOrderedElements(parseJson("[1]"), parseJson("""{"a": 1}"""))
  }

  they should "be supported after `..`, in a single depth-first pass" in {
    JsonPath.query("$..['a',0]", parseJson("""{"a": [1, {"a": 2}]}""")) should findOrderedElements(parseJson("""[1, {"a": 2}]"""), int(1), int(2))
    JsonPath.query("$..[1,*]", parseJson("[[1, 2]]")) should findOrderedElements(parseJson("[1, 2]"), int(1), int(2), int(2))
  }

  they should "not support filters after `..`" in {
    JsonPath.compile("$..[?(@.a),0]") shouldBe Left(JPError("Filters can't be mixed with other selectors after `..`"))
  }

  "Recursive wildcard" should "select the descendants but not the node itself" in {
    JsonPath.query("$..*", parseJson("""{"a": {"b": 1}}""")) should findOrderedElements(parseJson("""{"b": 1}"""), int(1))
    JsonPath.query("$..*", parseJson("[[1]]")) should findOrderedElements(parseJson("[1]"), int(1))
    JsonPath.query("$.a..*", parseJson("""{"a": {"b": 1}}""")) should findOrderedElements(int(1))
    JsonPath.query("$..*", parseJson("1")) should findOrderedElements()
    JsonPath.query("$..*", parseJson("{}")) should findOrderedElements()
  }

  "Recursive" should "honor filters directly on root" in {
    JsonPath.query("$[?(@.id==19434 && @.foo==1)].foo", parseJson(json)) should findOrderedElements(int(1))
  }

  it should "honor recursive filters from root" in {
    JsonPath.query("$..*[?(@.id==19434 && @.foo==1)].foo", parseJson(json)) should findOrderedElements(int(1))
  }

  "Searches" should "honor recursive field + recursive filter + recursive field" in {
    JsonPath.query("""$..changes..[?(@.selectmode)]..id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "honor recursive filter from root + recursive field" in {
    JsonPath.query("""$..[?(@.selectmode)]..id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "honor recursive filter from root + field" in {
    JsonPath.query("""$..[?(@.selectmode)].id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "honor recursive filter with wildcard from root + field" in {
    JsonPath.query("""$..*[?(@.selectmode)].id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "honor recursive filter with wildcard from root + recursive field" in {
    JsonPath.query("""$..*[?(@.selectmode)]..id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "honor deep array access filter" in {
    JsonPath.query("""$..changes[?(@[2][1].selectmode)][2][1].id""", parseJson(searches)) should findOrderedElements(text("1012"))
  }

  it should "work fine when filter contains parens" in {
    JsonPath.query("""$..*[?(@.message1=='bar(baz)')].id""", parseJson(valuesWithParensAndBraces)) should findOrderedElements(int(1))
  }

  it should "work fine when filter contains square braces" in {
    JsonPath.query("""$..*[?(@.message2=='bar[baz]')].id""", parseJson(valuesWithParensAndBraces)) should findOrderedElements(int(1))
  }
}

class OrderedElementsMatcher(expected: Iterable[Any]) extends Matcher[Either[JPError, Iterator[Any]]] {
  override def apply(input: Either[JPError, Iterator[Any]]): MatchResult =
    input match {
      case Right(it) =>
        val seq = it.toVector
        MatchResult(
          seq == expected,
          s"$seq does not contains the same elements as $expected",
          s"$seq is equal to $expected but it shouldn't"
        )
      case Left(e) =>
        MatchResult(
          matches = false,
          s"parsing issue, $e",
          s"parsing issue, $e"
        )
    }
}

trait JsonPathMatchers {
  def findOrderedElements(expected: Any*): OrderedElementsMatcher = new OrderedElementsMatcher(expected)

  class ElementsMatcher(expected: Iterable[Any]) extends Matcher[Either[JPError, Iterator[Any]]] {
    override def apply(input: Either[JPError, Iterator[Any]]): MatchResult =
      input match {
        case Right(it) =>
          val actualSeq = it.toVector
          val expectedSeq = expected.toVector

          val missing = expectedSeq.diff(actualSeq)
          val added = actualSeq.diff(expectedSeq)
          MatchResult(
            missing.isEmpty && added.isEmpty,
            if (missing.isEmpty) {
              s"$actualSeq should not contains $added"
            } else if (added.isEmpty) {
              s"$actualSeq is missing $missing"
            } else {
              s"$actualSeq is missing $missing and should not contains $added"
            },
            s"$actualSeq is equal to $expectedSeq but it shouldn't"
          )
        case Left(e) =>
          MatchResult(
            matches = false,
            s"parsing issue, $e",
            s"parsing issue, $e"
          )
      }
  }
  def findElements(expected: Any*): ElementsMatcher = new ElementsMatcher(expected)
}
