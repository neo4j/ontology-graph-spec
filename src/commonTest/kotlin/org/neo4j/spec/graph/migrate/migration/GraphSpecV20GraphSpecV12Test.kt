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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GraphSpecV20GraphSpecV12Test {

    private fun document(mappings: String) = """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
          "version": "1",
          "id": "test",
          "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
          "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
          "extensions": { "data_source_mappings": { "load": [ $mappings ] } }
        }
    """.trimIndent()

    private val identified = document(
        """
        { "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id" } }, "identifying_properties": ["id"] },
        {
          "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
          "from_node_identifier": [ { "node_property": "id", "relationship_column": "from_id" } ],
          "to_node_identifier": [ { "node_property": "id", "relationship_column": "to_id" } ]
        }
        """.trimIndent()
    )

    private fun encode(json: String, version: String = Version.V1_2) =
        GraphSpec.Json.encodeToString(GraphSpec.Json.decodeFromString(json), targetVersion = version)

    @Test
    fun `identifiers move back to key and target mappings`() {
        val encoded = encode(identified)
        assertTrue(encoded.contains("/1.2.0/schema.json"))
        assertTrue(encoded.contains("\"key\""))
        assertTrue(encoded.contains("\"from_node\""))
        assertTrue(encoded.contains("\"to_node\""))
        assertTrue(!encoded.contains("identifying_properties"))
        assertTrue(!encoded.contains("from_node_identifier"))
    }

    @Test
    fun `property names are written as the property id`() {
        val encoded = encode(identified)
        assertTrue(encoded.contains("\"name\": \"id\""))
    }

    @Test
    fun `a 1_2_0 document round trips`() {
        val encoded = encode(identified)
        assertEquals(
            GraphSpec.Json.decodeFromString(identified),
            GraphSpec.Json.decodeFromString(encoded)
        )
    }

    @Test
    fun `migrates down to 1_0_0`() {
        assertTrue(encode(identified, Version.V1).contains("/1.0.0/schema.json"))
    }

    @Test
    fun `identifying columns can't be migrated`() {
        val json = document(
            """{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["id"] }"""
        )
        assertFailsWith<IllegalArgumentException> { encode(json) }
    }

    @Test
    fun `node column identifiers can't be migrated`() {
        val json = document(
            """
            { "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
              "from_node_identifier": [ { "node_column": "id", "relationship_column": "from_id" } ] }
            """.trimIndent()
        )
        assertFailsWith<IllegalArgumentException> { encode(json) }
    }

    private fun withTools(extensions: String, node: String = "", relationship: String = "") = """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
          "version": "1",
          "id": "test",
          "nodes": { "a": { "properties": { "id": { "type": "STRING" } } $node } },
          "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } $relationship } },
          "extensions": { $extensions }
        }
    """.trimIndent()

    private val tool = """{ "type": "CANONICAL_READ_QUERY", "name": "N", "description": "D", "query": "RETURN 1" }"""

    @Test
    fun `tools can't be migrated`() {
        val root = assertFailsWith<IllegalArgumentException> {
            encode(withTools(""""tools": { "t": $tool }"""))
        }
        assertTrue(root.message!!.contains("/extensions/tools/t"))
        val node = assertFailsWith<IllegalArgumentException> {
            encode(withTools("", node = """, "extensions": { "tools": { "t": $tool } }"""))
        }
        assertTrue(node.message!!.contains("/nodes/a/extensions/tools/t"))
        val relationship = assertFailsWith<IllegalArgumentException> {
            encode(withTools("", relationship = """, "extensions": { "tools": { "t": $tool } }"""))
        }
        assertTrue(relationship.message!!.contains("/relationships/r/extensions/tools/t"))
    }

    @Test
    fun `empty tools migrate`() {
        val encoded = encode(withTools(""""tools": {}""", node = """, "extensions": { "tools": {} }"""))
        assertTrue(encoded.contains("/1.2.0/schema.json"))
        assertTrue(!encoded.contains("tools"))
        assertTrue(encode(identified).contains("/1.2.0/schema.json"))
    }
}
