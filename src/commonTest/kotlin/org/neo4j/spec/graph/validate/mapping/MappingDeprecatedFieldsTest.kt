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
package org.neo4j.spec.graph.validate.mapping

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.validate.Issue
import kotlin.test.Test
import kotlin.test.assertEquals

class MappingDeprecatedFieldsTest {

    private fun issues(mappings: String): List<Issue> {
        val model = GraphSpec.Json.decodeFromString(
            """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
              "version": "1",
              "id": "t",
              "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
              "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
              "extensions": { "data_source_mappings": { "load": [$mappings] } }
            }
            """.trimIndent()
        )
        return mutableListOf<Issue>().also { MappingDeprecatedFields.validate(model, it) }
    }

    @Test
    fun `pass when no deprecated field is set`() {
        val node =
            """{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_properties": ["id"] }"""
        val relationship = """{ "type": "RELATIONSHIP", "relationship": "r", "table": "t", "key": [] }"""
        assertEquals(emptyList(), issues("$node, $relationship"))
    }

    @Test
    fun `report deprecated fields with their replacement`() {
        val node = """{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "key": ["id"] }"""
        val relationship = """{ "type": "RELATIONSHIP", "relationship": "r", "table": "t", "key": ["w"],
            "from_node": { "label": "A", "properties": { "id": { "column": "f" } } },
            "to_node": { "properties": { "id": { "column": "t" } } } }"""
        val issues = issues("$node, $relationship")
        assertEquals(
            listOf(
                "/extensions/data_source_mappings/load/0/key",
                "/extensions/data_source_mappings/load/1/key",
                "/extensions/data_source_mappings/load/1/from_node",
                "/extensions/data_source_mappings/load/1/to_node"
            ),
            issues.map { it.path }
        )
        assertEquals(setOf("deprecated_mapping_field"), issues.map { it.code }.toSet())
        assertEquals(
            mapOf("field" to "from_node", "replacement" to "from_node_identifier"),
            issues[2].details
        )
    }
}
