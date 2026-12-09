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
package org.neo4j.spec.graph.model.extension.mapping

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.model.GraphModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MappingConversionTest {

    private fun model(mappings: String): GraphModel = GraphSpec.Json.decodeFromString(
        """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
          "version": "1",
          "id": "t",
          "nodes": { "a": { "properties": { "id": { "type": "STRING" }, "name": { "type": "STRING" } } } },
          "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
          "extensions": { "data_source_mappings": { "load": [$mappings] } }
        }
        """.trimIndent()
    )

    private val node = """{ "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id_col" } },
        "identifying_properties": ["id"] }"""

    private fun relationship(identifier: String) =
        """{ "type": "RELATIONSHIP", "relationship": "r", "table": "rt", "from_node_identifier": [$identifier] }"""

    @Test
    fun `convert to columns and back without changing the input`() {
        val input = model("$node, ${relationship("""{ "node_property": "id", "relationship_column": "f" }""")}")
        val before = GraphSpec.Json.encodeToString(input)
        val columns = GraphModel.convertMappingIdentification(input, MappingIdentification.COLUMNS)
        assertEquals(before, GraphSpec.Json.encodeToString(input))
        val nodeMapping = columns.extensions.dataSourceMappings.getValue("load")[0] as NodeMapping
        assertEquals(listOf("id_col"), nodeMapping.identifyingColumns)
        assertTrue(nodeMapping.identifyingProperties.isEmpty())
        val identifier = (columns.extensions.dataSourceMappings.getValue("load")[1] as RelationshipMapping)
            .fromNodeIdentifier.single()
        assertEquals(IdentifierMapping(nodeColumn = "id_col", relationshipColumn = "f"), identifier)
        val properties = columns.convertMappingIdentification(MappingIdentification.PROPERTIES)
        assertEquals(before, GraphSpec.Json.encodeToString(properties))
    }

    @Test
    fun `fail when an identifying property has no column`() {
        val input =
            model(
                """{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_properties": ["id"] }"""
            )
        assertFailsWith<MappingConversionException> {
            input.convertMappingIdentification(MappingIdentification.COLUMNS)
        }
    }

    @Test
    fun `fail when an identifying column isn't mapped to a property`() {
        val input =
            model("""{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["x"] }""")
        val error = assertFailsWith<MappingConversionException> {
            input.convertMappingIdentification(MappingIdentification.PROPERTIES)
        }
        assertEquals("Column 'x' of mapping 0 of 'load' isn't mapped to a property", error.message)
    }

    @Test
    fun `fail when the end node has no single node mapping`() {
        val identifier = relationship("""{ "node_property": "id", "relationship_column": "f" }""")
        val none = model(identifier)
        assertFailsWith<MappingConversionException> { none.convertMappingIdentification(MappingIdentification.COLUMNS) }
        val two = model("$node, $node, $identifier")
        assertFailsWith<MappingConversionException> { two.convertMappingIdentification(MappingIdentification.COLUMNS) }
    }

    @Test
    fun `fail when a node identifier column isn't mapped to a property of the end node`() {
        val input = model("$node, ${relationship("""{ "node_column": "other", "relationship_column": "f" }""")}")
        assertFailsWith<MappingConversionException> {
            input.convertMappingIdentification(MappingIdentification.PROPERTIES)
        }
    }
}
