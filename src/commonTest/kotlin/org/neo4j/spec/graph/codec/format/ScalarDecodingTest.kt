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
package org.neo4j.spec.graph.codec.format

import kotlinx.serialization.SerializationException
import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * How scalars that don't match the declared type of a field are read: nulls for non-nullable fields, numbers and
 * strings that stand in for each other, and the special floating point values. These are the errors and leniencies
 * that the spec-test documents can't express because every document there decodes successfully.
 */
class ScalarDecodingTest {

    private val schema = "https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json"
    private val yamlHead = "schema: \"$schema\"\nversion: \"1\"\nid: test\n"

    private fun yaml(body: String) = GraphSpec.Yaml.decodeFromString(yamlHead + body)

    private fun json(body: String): GraphModel =
        GraphSpec.Json.decodeFromString("""{"schema": "$schema", "version": "1", "id": "test", $body}""")

    private fun yamlNode(properties: String) =
        yaml("nodes:\n  a:\n    properties:\n      p: $properties\n").nodes.getValue("a")

    private fun jsonNode(properties: String) = json("\"nodes\": {\"a\": {\"properties\": {\"p\": $properties}}}")
        .nodes.getValue("a")

    // Null in non-nullable string fields

    @Test
    fun `yaml null in a non-nullable string is rejected`() {
        for (nul in listOf("null", "~", "NULL")) {
            assertFailsWith<SerializationException>(nul) { yaml("name: $nul") }
            assertFailsWith<SerializationException>(nul) { yaml("name: n\ndescription: $nul") }
            assertFailsWith<SerializationException>(nul) { yamlNode("{ type: STRING, description: $nul }") }
            assertFailsWith<SerializationException>(nul) { yamlNode("{ type: STRING, pattern: $nul }") }
        }
    }

    @Test
    fun `json null in a non-nullable string is rejected`() {
        assertFailsWith<SerializationException> { json("\"name\": null") }
        assertFailsWith<SerializationException> { json("\"name\": \"n\", \"description\": null") }
        assertFailsWith<SerializationException> { jsonNode("{\"type\": \"STRING\", \"description\": null}") }
    }

    @Test
    fun `yaml null in a mapping column is rejected`() {
        val mapping = """
            nodes:
              a: {}
            extensions:
              data_source_mappings:
                m:
                  - type: NODE
                    node: a
                    table: t
                    properties:
                      p: { column: NULL_VALUE }
        """.trimIndent() + "\n"
        for (nul in listOf("null", "~")) {
            assertFailsWith<SerializationException>(nul) { yaml("name: n\n" + mapping.replace("NULL_VALUE", nul)) }
        }
    }

    @Test
    fun `yaml null in a nullable field is the same as leaving it out`() {
        for (nul in listOf("null", "~", "NULL")) {
            assertNull(
                yamlNode("{ type: \"VECTOR<FLOAT32>\", dimension: $nul }").properties.getValue("p").dimension,
                nul
            )
        }
        assertNull(jsonNode("{\"type\": \"VECTOR<FLOAT32>\", \"dimension\": null}").properties.getValue("p").dimension)
    }

    @Test
    fun `yaml Null is not a null`() {
        // The YAML library only reads null, ~ and NULL as null, Null is a string
        assertEquals("Null", yaml("name: n\ndescription: Null").description)
        assertFailsWith<SerializationException> { yamlNode("{ type: \"VECTOR<FLOAT32>\", dimension: Null }") }
    }

    // Numbers and strings

    @Test
    fun `yaml numbers and booleans in string fields are strings with their original text`() {
        val model = yaml("name: 2024\ndescription: 1.5")
        assertEquals("2024", model.name)
        assertEquals("1.5", model.description)

        val property = yamlNode("{ type: STRING, description: true, one_of: [2024, 1.5, 007, 1e3, true, -5] }")
            .properties.getValue("p")
        assertEquals("true", property.description)
        assertEquals(listOf("2024", "1.5", "007", "1e3", "true", "-5"), property.oneOf)
    }

    @Test
    fun `json numbers and booleans in string fields are strings`() {
        val model = json("\"name\": 2024, \"description\": 1.5")
        assertEquals("2024", model.name)
        assertEquals("1.5", model.description)

        val property = jsonNode("{\"type\": \"STRING\", \"description\": true, \"one_of\": [2024, 1.5, true, -5]}")
            .properties.getValue("p")
        assertEquals("true", property.description)
        assertEquals(listOf("2024", "1.5", "true", "-5"), property.oneOf)
    }

    @Test
    fun `numbers and booleans in a mapping column are strings`() {
        for ((written, expected) in mapOf(
            "2024" to "2024",
            "1.5" to "1.5",
            "true" to "true",
            "007" to "007",
            "-5" to "-5"
        )) {
            val model = yaml(
                "name: n\nnodes:\n  a: {}\nextensions:\n  data_source_mappings:\n    m:\n      - type: NODE\n" +
                    "        node: a\n        table: t\n        properties:\n          p: { column: $written }\n"
            )
            val mapping = model.extensions.dataSourceMappings.getValue("m").single() as NodeMapping
            assertEquals(expected, mapping.properties.getValue("p").column, written)

            val block = yaml(
                "name: n\nnodes:\n  a: {}\nextensions:\n  data_source_mappings:\n    m:\n      - type: NODE\n" +
                    "        node: a\n        table: t\n        properties:\n          p:\n            column: $written\n"
            )
            val blockMapping = block.extensions.dataSourceMappings.getValue("m").single() as NodeMapping
            assertEquals(expected, blockMapping.properties.getValue("p").column, written)
        }
    }

    @Test
    fun `numbers and booleans in a json mapping column are strings`() {
        for (written in listOf("2024", "1.5", "true")) {
            val model = json(
                "\"nodes\": {\"a\": {}}, \"extensions\": {\"data_source_mappings\": {\"m\": [{\"type\": \"NODE\", " +
                    "\"node\": \"a\", \"table\": \"t\", \"properties\": {\"p\": {\"column\": $written}}}]}}"
            )
            val mapping = model.extensions.dataSourceMappings.getValue("m").single() as NodeMapping
            assertEquals(written, mapping.properties.getValue("p").column)
        }
    }

    @Test
    fun `quoted numbers in integer fields are integers`() {
        for (written in listOf("4", "\"4\"", "'4'")) {
            assertEquals(
                4,
                yamlNode("{ type: \"VECTOR<FLOAT32>\", dimension: $written }").properties.getValue("p").dimension
            )
        }
        for (written in listOf("4", "\"4\"")) {
            assertEquals(
                4,
                jsonNode("{\"type\": \"VECTOR<FLOAT32>\", \"dimension\": $written}").properties.getValue("p").dimension
            )
        }
    }

    @Test
    fun `quoted numbers in a relationship end count are integers`() {
        val yaml =
            yaml(
                "nodes:\n  a: {}\nrelationships:\n  r:\n    type: R\n    from: { node: a, count: \"2\" }\n    to: { node: a }\n"
            )
        assertEquals(2, yaml.relationships.getValue("r").from.count)
        val json =
            json(
                "\"nodes\": {\"a\": {}}, \"relationships\": {\"r\": {\"type\": \"R\", \"from\": {\"node\": \"a\", \"count\": \"2\"}, \"to\": {\"node\": \"a\"}}}"
            )
        assertEquals(2, json.relationships.getValue("r").from.count)
    }

    @Test
    fun `quoted numbers in a float field are floats`() {
        val yaml = yaml("nodes:\n  a:\n    extensions:\n      display: { x: \"2024\", y: \"12.5\" }\n")
        assertEquals(2024.0, yaml.nodes.getValue("a").extensions.display?.x)
        assertEquals(12.5, yaml.nodes.getValue("a").extensions.display?.y)
        val json = json("\"nodes\": {\"a\": {\"extensions\": {\"display\": {\"x\": \"2024\", \"y\": \"12.5\"}}}}")
        assertEquals(2024.0, json.nodes.getValue("a").extensions.display?.x)
        assertEquals(12.5, json.nodes.getValue("a").extensions.display?.y)
    }

    @Test
    fun `values that are not whole numbers are rejected in integer fields`() {
        for (written in listOf("1.5", "4.0", "true", "\"four\"")) {
            assertFailsWith<SerializationException>(written) {
                yamlNode("{ type: \"VECTOR<FLOAT32>\", dimension: $written }")
            }
            assertFailsWith<SerializationException>(written) {
                jsonNode("{\"type\": \"VECTOR<FLOAT32>\", \"dimension\": $written}")
            }
        }
    }

    // NaN and Infinity

    @Test
    fun `non-finite numbers in float fields are rejected`() {
        for (written in listOf("NaN", "Infinity", "-Infinity", ".nan", ".inf", "1e400")) {
            assertFailsWith<SerializationException>(written) {
                yaml("nodes:\n  a:\n    extensions:\n      display: { x: $written, y: 1 }\n")
            }
            assertFailsWith<SerializationException>(written) {
                json("\"nodes\": {\"a\": {\"extensions\": {\"display\": {\"x\": $written, \"y\": 1}}}}")
            }
        }
        // Quoting doesn't help as the string is read as a number
        assertFailsWith<SerializationException> {
            yaml("nodes:\n  a:\n    extensions:\n      display: { x: \"NaN\", y: 1 }\n")
        }
        assertFailsWith<SerializationException> {
            json("\"nodes\": {\"a\": {\"extensions\": {\"display\": {\"x\": \"NaN\", \"y\": 1}}}}")
        }
    }

    @Test
    fun `non-finite numbers in custom values are rejected when json is written`() {
        // 1e400 overflows to infinity when read, so it's accepted but can't be written back
        for (written in listOf("NaN", "Infinity", "1e400")) {
            val model = json("\"extensions\": {\"custom\": {\"a\": {\"v\": $written}}}")
            assertFailsWith<SerializationException>(written) { GraphSpec.Json.encodeToString(model) }
            assertFailsWith<SerializationException>(written) { GraphSpec.Yaml.encodeToString(model) }
        }
        // YAML infinity and NaN spellings aren't JSON numbers
        for (written in listOf(".nan", ".inf", ".NaN", ".Inf")) {
            assertFailsWith<SerializationException>(written) {
                json("\"extensions\": {\"custom\": {\"a\": {\"v\": $written}}}")
            }
        }
    }

    @Test
    fun `non-finite spellings in yaml custom values are strings`() {
        val model = yaml("extensions:\n  custom:\n    a:\n      v: [NaN, Infinity, .nan, .inf, .NaN, .Inf]\n")
        val values = (model.extensions.custom.getValue("a") as Map<*, *>)["v"]
        assertEquals(listOf("NaN", "Infinity", ".nan", ".inf", ".NaN", ".Inf"), values)
        val written = GraphSpec.Yaml.encodeToString(model)
        for (string in listOf("NaN", "Infinity", ".nan", ".inf", ".NaN", ".Inf")) {
            assertEquals(true, written.contains("- \"$string\""), "$string is quoted in\n$written")
        }
    }

    @Test
    fun `quoted non-finite spellings in custom values are strings in both formats`() {
        val yamlModel = yaml("extensions:\n  custom:\n    a:\n      v: \"NaN\"\n      w: '.inf'\n")
        val jsonModel = json("\"extensions\": {\"custom\": {\"a\": {\"v\": \"NaN\", \"w\": \".inf\"}}}")
        for (model in listOf(yamlModel, jsonModel)) {
            assertEquals(mapOf("v" to "NaN", "w" to ".inf"), model.extensions.custom.getValue("a"))
            assertEquals(model, GraphSpec.Json.decodeFromString(GraphSpec.Json.encodeToString(model)))
        }
    }
}
