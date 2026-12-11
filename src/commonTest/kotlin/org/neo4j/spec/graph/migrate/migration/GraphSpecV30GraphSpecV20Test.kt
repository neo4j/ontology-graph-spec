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
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.model.property.Neo4jType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GraphSpecV30GraphSpecV20Test {

    private val document = """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
          "version": "1",
          "id": "test",
          "nodes": {
            "a": {
              "properties": {
                "id": { "type": "STRING" },
                "v": { "type": "VECTOR<FLOAT32>", "dimension": 3 },
                "l": { "type": "LIST<INTEGER>" }
              }
            }
          },
          "extensions": {
            "data_source_tables": {
              "t": { "source": "s", "columns": [ { "name": "c", "suggested": "FLOAT", "supported": ["FLOAT", "STRING"] } ] }
            }
          }
        }
    """.trimIndent()

    private fun encode(version: String) =
        GraphSpec.Json.encodeToString(GraphSpec.Json.decodeFromString(document), targetVersion = version)

    @Test
    fun `only the version changes when writing 2_0_0`() {
        val encoded = encode(Version.V2_0)
        assertTrue(encoded.contains("/2.0.0/schema.json"))
        assertEquals(
            GraphSpec.Json.encodeToString(GraphSpec.Json.decodeFromString(document)).replace("/3.0.0/", "/2.0.0/"),
            encoded
        )
    }

    @Test
    fun `a 2_0_0 document round trips`() {
        assertEquals(
            GraphSpec.Json.decodeFromString(document),
            GraphSpec.Json.decodeFromString(encode(Version.V2_0))
        )
    }

    @Test
    fun `migrates down to 1_2_0`() {
        val encoded = encode(Version.V1_2)
        assertTrue(encoded.contains("/1.2.0/schema.json"))
        assertEquals(
            GraphSpec.Json.decodeFromString(document),
            GraphSpec.Json.decodeFromString(encoded)
        )
    }

    private fun withListUuid(
        nodeType: String = "STRING",
        relationshipType: String = "STRING",
        suggested: String = "STRING",
        supported: String = "\"STRING\""
    ) = """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
          "version": "1",
          "id": "test",
          "nodes": { "person": { "labels": { "identifier": "Person" }, "properties": { "ids": { "type": "$nodeType" } } } },
          "relationships": {
            "knows": {
              "type": "KNOWS",
              "from": { "node": "person" },
              "to": { "node": "person" },
              "properties": { "via": { "type": "$relationshipType" } }
            }
          },
          "extensions": {
            "data_source_tables": {
              "t": { "source": "s", "columns": [ { "name": "c", "suggested": "$suggested", "supported": [$supported] } ] }
            }
          }
        }
    """.trimIndent()

    private fun encodeListUuid(version: String) =
        GraphSpec.Json.encodeToString(GraphSpec.Json.decodeFromString(listUuidDocument), targetVersion = version)

    private val listUuidDocument = withListUuid(
        nodeType = "LIST<UUID>",
        relationshipType = "LIST<UUID>",
        suggested = "LIST<UUID>",
        supported = "\"LIST<UUID>\", \"LIST<STRING>\", \"UUID\""
    )

    @Test
    fun `maps LIST UUID to LIST STRING when writing older versions`() {
        for (version in listOf(Version.V2_0, Version.V1_2)) {
            val model = GraphSpec.Json.decodeFromString(encodeListUuid(version))
            assertEquals(Neo4jType.LIST_STRING, model.nodes!!.getValue("person").properties!!.getValue("ids").type)
            assertEquals(
                Neo4jType.LIST_STRING,
                model.relationships!!.getValue("knows").properties!!.getValue("via").type
            )
            val column = model.extensions!!.dataSourceTables!!.getValue("t").columns!![0]
            assertEquals(Neo4jType.LIST_STRING, column.suggested)
            assertEquals(listOf(Neo4jType.LIST_STRING, Neo4jType.UUID), column.supported)
        }
    }

    @Test
    fun `writes LIST STRING in the 2_0_0 output`() {
        val encoded = encodeListUuid(Version.V2_0)
        assertTrue(encoded.contains("/2.0.0/schema.json"))
        assertFalse(encoded.contains("LIST<UUID>"))
    }

    @Test
    fun `a model with LIST UUID converts to the data model`() {
        val model = GraphSpec.Json.decodeFromString(listUuidDocument)
        val converted = GraphSpec.Json.encodeToString(
            model,
            targetType = Type.DATA_MODEL,
            targetVersion = Version.DATA_MODEL_V3_0
        )
        assertTrue(converted.contains("\"array\""))
        assertFalse(converted.contains("LIST<UUID>"))
    }

    @Test
    fun `UUID without the list is still written as 2_0_0`() {
        val encoded = encode(Version.V2_0)
        assertTrue(encoded.contains("/2.0.0/schema.json"))
        val uuid = GraphSpec.Json.decodeFromString(withListUuid(nodeType = "UUID", suggested = "UUID"))
        assertTrue(GraphSpec.Json.encodeToString(uuid, targetVersion = Version.V2_0).contains("/2.0.0/schema.json"))
    }

    @Test
    fun `LIST UUID round trips at 3_0_0`() {
        val json = withListUuid(nodeType = "LIST<UUID>", suggested = "LIST<UUID>", supported = "\"LIST<UUID>\"")
        val model = GraphSpec.Json.decodeFromString(json)
        assertEquals(model, GraphSpec.Json.decodeFromString(GraphSpec.Json.encodeToString(model)))
        assertTrue(GraphSpec.Json.encodeToString(model).contains("\"LIST<UUID>\""))
    }
}
