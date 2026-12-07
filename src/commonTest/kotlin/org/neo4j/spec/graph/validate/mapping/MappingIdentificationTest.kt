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

class MappingIdentificationTest {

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
        return mutableListOf<Issue>().also { MappingIdentification.validate(model, it) }
    }

    private fun relationship(identifier: String) =
        """{ "type": "RELATIONSHIP", "relationship": "r", "table": "t", "from_node_identifier": [$identifier] }"""

    @Test
    fun `pass when every mapping uses one style`() {
        val node = """{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["id"] }"""
        assertEquals(
            emptyList(),
            issues("$node, ${relationship("""{ "node_column": "id", "relationship_column": "f" }""")}")
        )
    }

    @Test
    fun `report fields of the other style than the first`() {
        val node = """{ "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id" } },
            "identifying_properties": ["id"], "identifying_columns": ["id"] }"""
        val issues = issues("$node, ${relationship("""{ "node_column": "id", "relationship_column": "f" }""")}")
        assertEquals(
            listOf(
                "/extensions/data_source_mappings/load/0/identifying_columns",
                "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column"
            ),
            issues.map { it.path }
        )
        assertEquals(setOf("mixed_mapping_identification"), issues.map { it.code }.toSet())
        assertEquals(mapOf("style" to "properties"), issues.first().details)
    }
}
