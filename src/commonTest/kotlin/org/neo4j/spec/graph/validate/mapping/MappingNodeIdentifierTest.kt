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

class MappingNodeIdentifierTest {

    private fun issues(
        from: String,
        to: String = """{ "node_property": "id", "relationship_column": "to_id" }"""
    ): List<Issue> {
        val model = GraphSpec.Json.decodeFromString(
            """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
              "version": "1",
              "id": "t",
              "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
              "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
              "extensions": {
                "data_source_mappings": {
                  "load": [
                    { "type": "RELATIONSHIP", "relationship": "r", "table": "t",
                      "from_node_identifier": [$from], "to_node_identifier": [$to] }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        return mutableListOf<Issue>().also { MappingNodeIdentifier.validate(model, it) }
    }

    @Test
    fun `pass for a property or a column identifier`() {
        assertEquals(emptyList(), issues("""{ "node_column": "id", "relationship_column": "from_id" }"""))
    }

    @Test
    fun `fail when both or neither of node property and node column are set`() {
        val both = issues("""{ "node_property": "id", "node_column": "id", "relationship_column": "from_id" }""")
        assertEquals(listOf("invalid_mapping_node_identifier"), both.map { it.code })
        assertEquals("/extensions/data_source_mappings/load/0/from_node_identifier/0", both.single().path)
        val neither = issues("""{ "relationship_column": "from_id" }""")
        assertEquals(listOf("invalid_mapping_node_identifier"), neither.map { it.code })
    }

    @Test
    fun `fail when the node property is unknown`() {
        val issues = issues("""{ "node_property": "nope", "relationship_column": "from_id" }""")
        assertEquals("unknown_mapping_node_identifier_property", issues.single().code)
        assertEquals(
            "/extensions/data_source_mappings/load/0/from_node_identifier/0/node_property",
            issues.single().path
        )
        assertEquals(mapOf("node" to "a", "property" to "nope"), issues.single().details)
    }
}
