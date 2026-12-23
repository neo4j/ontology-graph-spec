/*
 * Copyright (c) "Neo4j"
 * Neo4j Sweden AB [https://neo4j.com]
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.neo4j.spec.graph.migrate.migration

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.validate.length.StringLength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GraphSpecV31GraphSpecV30Test {

    private val long = "a".repeat(LEGACY_DESCRIPTION_LENGTH + 1)

    private fun document(description: String = long) = """
        {
          "schema": "${Version.schemaUrl(Version.V3_1)}",
          "version": "1",
          "id": "test",
          "description": "$description",
          "nodes": {
            "n": {
              "labels": { "identifier": "N" },
              "description": "$description",
              "properties": { "p": { "type": "STRING", "description": "$description" } },
              "extensions": {
                "tools": {
                  "node_tool": {
                    "type": "CANONICAL_READ_QUERY", "name": "Node tool",
                    "description": "$description", "query": "RETURN 1"
                  }
                }
              }
            }
          },
          "relationships": {
            "r": {
              "type": "R", "from": { "node": "n" }, "to": { "node": "n" },
              "description": "$description",
              "properties": { "p": { "type": "STRING", "description": "$description" } },
              "extensions": {
                "tools": {
                  "rel_tool": {
                    "type": "CANONICAL_READ_QUERY", "name": "Rel tool",
                    "description": "$description", "query": "RETURN 1"
                  }
                }
              }
            }
          },
          "extensions": {
            "tools": {
              "root_tool": {
                "type": "CANONICAL_READ_QUERY", "name": "Root tool",
                "description": "$description", "query": "RETURN 1"
              }
            }
          }
        }
    """.trimIndent()

    private fun downgrade(text: String): String {
        val model = GraphSpec.Json.decodeFromString(text)
        return GraphSpec.Json.encodeToString(model, targetVersion = Version.V3_0)
    }

    @Test
    fun `downgrade truncates nested descriptions but not the model description`() {
        val downgraded = downgrade(document())
        val model = GraphSpec.Json.decodeFromString(downgraded)
        val expected = "a".repeat(LEGACY_DESCRIPTION_LENGTH)

        assertTrue(downgraded.contains(Version.schemaUrl(Version.V3_0)))
        assertEquals(Version.schemaUrl(Version.LATEST), model.schema)
        assertEquals(long, model.description)
        assertEquals(expected, model.nodes.getValue("n").description)
        assertEquals(expected, model.nodes.getValue("n").properties.getValue("p").description)
        assertEquals(expected, model.nodes.getValue("n").extensions.tools.getValue("node_tool").description)
        assertEquals(expected, model.relationships.getValue("r").description)
        assertEquals(expected, model.relationships.getValue("r").properties.getValue("p").description)
        assertEquals(expected, model.relationships.getValue("r").extensions.tools.getValue("rel_tool").description)
        assertEquals(expected, model.extensions.tools.getValue("root_tool").description)
    }

    @Test
    fun `downgrade truncates by code point`() {
        val emoji = "\uD83D\uDE00".repeat(LEGACY_DESCRIPTION_LENGTH + 1)
        val model = GraphSpec.Json.decodeFromString(downgrade(document(emoji)))

        val description = model.nodes.getValue("n").description
        assertEquals(LEGACY_DESCRIPTION_LENGTH, StringLength.codePointLength(description))
        assertEquals("\uD83D\uDE00".repeat(LEGACY_DESCRIPTION_LENGTH), description)
    }

    @Test
    fun `upgrading from 3_0 keeps descriptions and stamps the latest version`() {
        val model = GraphSpec.Json.decodeFromString(document("a".repeat(LEGACY_DESCRIPTION_LENGTH)))
        val asV30 = GraphSpec.Json.encodeToString(model, targetVersion = Version.V3_0)
        val upgraded = GraphSpec.Json.decodeFromString(asV30)

        assertEquals(Version.schemaUrl(Version.LATEST), upgraded.schema)
        assertEquals("a".repeat(LEGACY_DESCRIPTION_LENGTH), upgraded.nodes.getValue("n").description)
    }

    private companion object {
        const val LEGACY_DESCRIPTION_LENGTH = 1024
    }
}
