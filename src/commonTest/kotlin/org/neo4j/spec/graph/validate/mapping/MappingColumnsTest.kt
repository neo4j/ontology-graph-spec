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

class MappingColumnsTest {

    private fun issues(mappings: String): List<Issue> {
        val model = GraphSpec.Json.decodeFromString(
            """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
              "version": "1",
              "id": "t",
              "nodes": { "a": {} },
              "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
              "extensions": {
                "data_source_tables": {
                  "nodes": { "source": "local", "columns": [{ "name": "id" }] },
                  "rels": { "source": "local", "columns": [{ "name": "from_id" }, { "name": "to_id" }] }
                },
                "data_source_mappings": { "load": [$mappings] }
              }
            }
            """.trimIndent()
        )
        return mutableListOf<Issue>().also { MappingColumns.validate(model, it) }
    }

    private val node =
        """{ "type": "NODE", "node": "a", "table": "nodes", "properties": {}, "identifying_columns": ["id"] }"""

    @Test
    fun `pass when every column is in its table`() {
        val relationship = """{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels",
            "from_node_identifier": [{ "node_column": "id", "relationship_column": "from_id" }] }"""
        assertEquals(emptyList(), issues("$node, $relationship"))
    }

    @Test
    fun `fail on unknown identifying, relationship and node columns`() {
        val relationship = """{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels",
            "identifying_columns": ["x"], "from_node_identifier": [{ "node_column": "y", "relationship_column": "z" }] }"""
        val issues = issues("$node, $relationship")
        assertEquals(
            setOf(
                "/extensions/data_source_mappings/load/1/identifying_columns/0" to
                    mapOf("table" to "rels", "column" to "x"),
                "/extensions/data_source_mappings/load/1/from_node_identifier/0/relationship_column" to
                    mapOf("table" to "rels", "column" to "z"),
                "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column" to
                    mapOf("table" to "nodes", "column" to "y")
            ),
            issues.map { it.path to it.details }.toSet()
        )
        assertEquals(setOf("unknown_mapping_column"), issues.map { it.code }.toSet())
    }

    @Test
    fun `skip tables which are not declared`() {
        assertEquals(
            emptyList(),
            issues(
                """{ "type": "NODE", "node": "a", "table": "other", "properties": {}, "identifying_columns": ["q"] }"""
            )
        )
    }
}
