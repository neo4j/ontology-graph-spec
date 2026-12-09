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
package org.neo4j.spec.graph.model.extension.tool

import org.neo4j.spec.graph.GraphSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToolCodecTest {

    private fun document(tool: String) = """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
          "version": "1",
          "id": "test",
          "extensions": { "tools": { "t": $tool } }
        }
    """.trimIndent()

    private val full = """
        { "type": "CANONICAL_WRITE_QUERY", "name": "N", "description": "D", "query": "RETURN 1",
          "parameters": { "p": { "type": "LIST<STRING>", "description": "P" }, "q": { "type": "INTEGER" } } }
    """.trimIndent()

    @Test
    fun `decodes a tool`() {
        val tool = GraphSpec.Json.decodeFromString(document(full)).extensions.tools.getValue("t")
        assertEquals(ToolType.CANONICAL_WRITE_QUERY, tool.type)
        assertEquals("N", tool.name)
        assertEquals("D", tool.description)
        assertEquals("RETURN 1", tool.query)
        assertEquals(ToolParameter(ToolParameterType.LIST_STRING, "P"), tool.parameters["p"])
        assertEquals(ToolParameter(ToolParameterType.INTEGER), tool.parameters["q"])
    }

    @Test
    fun `round trips and omits empty fields`() {
        val model = GraphSpec.Json.decodeFromString(document(full))
        assertEquals(model, GraphSpec.Json.decodeFromString(GraphSpec.Json.encodeToString(model)))
        assertEquals(model, GraphSpec.Yaml.decodeFromString(GraphSpec.Yaml.encodeToString(model)))
        val minimal = GraphSpec.Json.decodeFromString(
            document("""{ "type": "CANONICAL_READ_QUERY", "name": "N", "description": "D", "query": "Q" }""")
        )
        val encoded = GraphSpec.Json.encodeToString(minimal)
        assertFalse(encoded.contains("parameters"))
        val untyped = GraphSpec.Json.decodeFromString(
            document(
                """{ "type": "CANONICAL_READ_QUERY", "name": "N", "description": "D", "query": "Q", "parameters": { "p": { "type": "STRING" } } }"""
            )
        )
        assertFalse(GraphSpec.Json.encodeToString(untyped).contains("\"description\": \"\""))
    }

    @Test
    fun `required fields and the type must be present and known`() {
        for (missing in listOf("type", "name", "description", "query")) {
            val fields =
                mapOf("type" to "CANONICAL_READ_QUERY", "name" to "N", "description" to "D", "query" to "Q") - missing
            val tool = fields.entries.joinToString(", ", "{ ", " }") { "\"${it.key}\": \"${it.value}\"" }
            assertFails("missing $missing") { GraphSpec.Json.decodeFromString(document(tool)) }
        }
        assertFails { GraphSpec.Json.decodeFromString(document(full.replace("CANONICAL_WRITE_QUERY", "NOPE"))) }
        assertFails {
            GraphSpec.Json.decodeFromString(document(full.replace("\"q\": { \"type\": \"INTEGER\" }", "\"q\": {}")))
        }
    }

    @Test
    fun `decodes every supported parameter type`() {
        for (type in ToolParameterType.entries) {
            val token = ToolParameterType.toString(type)
            val json = full.replace("\"INTEGER\"", "\"$token\"")
            val tool = GraphSpec.Json.decodeFromString(document(json)).extensions.tools.getValue("t")
            assertEquals(type, tool.parameters.getValue("q").type, token)
        }
    }

    @Test
    fun `rejects parameter types outside the supported subset`() {
        for (token in listOf(
            "POINT",
            "LIST<POINT>",
            "DATE",
            "ANY",
            "LIST<ANY>",
            "VECTOR<FLOAT>",
            "FLOAT32",
            "INTEGER64"
        )) {
            val json = document(full.replace("\"INTEGER\"", "\"$token\""))
            assertFails(token) { GraphSpec.Json.decodeFromString(json) }
            val yaml = GraphSpec.Yaml.encodeToString(GraphSpec.Json.decodeFromString(document(full)))
                .replace("type: \"INTEGER\"", "type: \"$token\"")
            assertFails("$token in YAML") { GraphSpec.Yaml.decodeFromString(yaml) }
        }
    }

    @Test
    fun `unknown keys are ignored`() {
        val tool = GraphSpec.Json.decodeFromString(document(full.replace("\"query\"", "\"extra\": 1, \"query\"")))
            .extensions.tools.getValue("t")
        assertTrue(tool.query == "RETURN 1")
    }
}
