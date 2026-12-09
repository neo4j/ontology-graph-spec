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

class MappingIdentifyingConsistencyTest {

    private fun issues(mappings: String, second: String = ""): List<Issue> {
        val model = GraphSpec.Json.decodeFromString(
            """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
              "version": "1",
              "id": "t",
              "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
              "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
              "extensions": { "data_source_mappings": { "load": [$mappings]${if (second.isEmpty()) "" else ", \"other\": [$second]"} } }
            }
            """.trimIndent()
        )
        return mutableListOf<Issue>().also { MappingIdentifyingConsistency.validate(model, it) }
    }

    private fun node(table: String, identifying: String) =
        """{ "type": "NODE", "node": "a", "table": "$table", "properties": {}, $identifying }"""

    private fun relationship(table: String, identifying: String = "") =
        """{ "type": "RELATIONSHIP", "relationship": "r", "table": "$table"$identifying }"""

    @Test
    fun `pass when mappings of an entity share identifying fields in any order`() {
        val one = node("t1", """"identifying_properties": ["x", "y"]""")
        val two = node("t2", """"identifying_properties": ["y", "x"]""")
        assertEquals(emptyList(), issues("$one, $two", relationship("t3")))
    }

    @Test
    fun `report node mappings with different identifying fields than the first`() {
        val first = node("t1", """"identifying_columns": ["id"]""")
        val columns = node("t2", """"identifying_columns": ["ssn"]""")
        val properties = node("t3", """"identifying_properties": ["id"]""")
        val issues = issues("$first, $columns", properties)
        assertEquals(
            listOf(
                "/extensions/data_source_mappings/load/1/identifying_columns",
                "/extensions/data_source_mappings/other/0/identifying_properties",
                "/extensions/data_source_mappings/other/0/identifying_columns"
            ),
            issues.map { it.path }
        )
        assertEquals(setOf("inconsistent_node_mapping_key"), issues.map { it.code }.toSet())
        assertEquals(mapOf("node" to "a"), issues.first().details)
    }

    @Test
    fun `skip node mappings without identifying fields`() {
        val first = node("t1", """"identifying_columns": ["id"]""")
        assertEquals(emptyList(), issues("$first, ${node("t2", """"mode": "MERGE"""")}"))
    }

    @Test
    fun `report relationship mappings with different identifying fields than the first`() {
        val first = relationship("t1", """, "identifying_properties": ["w"]""")
        val second = relationship("t2")
        val issues = issues("$first, $second")
        assertEquals(
            listOf("/extensions/data_source_mappings/load/1/identifying_properties"),
            issues.map { it.path }
        )
        assertEquals("inconsistent_relationship_mapping_key", issues.single().code)
        assertEquals(mapOf("relationship" to "r"), issues.single().details)
    }
}
