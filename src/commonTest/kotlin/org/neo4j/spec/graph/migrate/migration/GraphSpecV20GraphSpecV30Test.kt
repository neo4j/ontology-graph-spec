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
import org.neo4j.spec.graph.model.property.Neo4jType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GraphSpecV20GraphSpecV30Test {

    private fun document(
        propertyTypes: List<String> = emptyList(),
        suggested: String = "STRING",
        supported: List<String> = emptyList(),
        version: String = "2.0.0",
        relationshipType: String = if (version == "2.0.0") "LIST<FLOAT32>" else "LIST<FLOAT>"
    ): String {
        val properties = propertyTypes.withIndex().joinToString(",") { (i, type) ->
            "\"p$i\": { \"type\": \"$type\" }"
        }
        val supports = supported.joinToString(",") { "\"$it\"" }
        return """
        {
          "schema": "https://neo4j.com/docs/ontology-graph-spec/$version/schema.json",
          "version": "1",
          "id": "test",
          "nodes": { "a": { "properties": { $properties } } },
          "relationships": {
            "r": {
              "type": "R", "from": { "node": "a" }, "to": { "node": "a" },
              "properties": { "q": { "type": "$relationshipType" } }
            }
          },
          "extensions": {
            "data_source_tables": {
              "t": {
                "source": "s",
                "columns": [ { "name": "c", "suggested": "$suggested", "supported": [ $supports ] } ]
              }
            }
          }
        }
        """.trimIndent()
    }

    private fun decode(json: String) = GraphSpec.Json.decodeFromString(json)

    private fun types(json: String) = decode(json).nodes.getValue("a").properties.values.map { it.type }

    private fun column(json: String) = decode(json).extensions.dataSourceTables.getValue("t").columns.single()

    @Test
    fun `property types are mapped`() {
        val input = listOf(
            "FLOAT32", "LIST<FLOAT32>", "INTEGER8", "INTEGER16", "INTEGER32",
            "LIST<INTEGER8>", "LIST<INTEGER16>", "LIST<INTEGER32>", "LIST<ANY>"
        )
        val expected = listOf(
            Neo4jType.FLOAT, Neo4jType.LIST_FLOAT, Neo4jType.INTEGER, Neo4jType.INTEGER, Neo4jType.INTEGER,
            Neo4jType.LIST_INTEGER, Neo4jType.LIST_INTEGER, Neo4jType.LIST_INTEGER, Neo4jType.ANY
        )
        assertEquals(expected, types(document(input)))
    }

    @Test
    fun `relationship property types are mapped`() {
        val model = decode(document())
        assertEquals(Neo4jType.LIST_FLOAT, model.relationships.getValue("r").properties.getValue("q").type)
    }

    @Test
    fun `vector types are unchanged`() {
        val input = listOf("VECTOR<FLOAT32>", "VECTOR<INTEGER8>", "VECTOR<FLOAT>")
        assertEquals(
            listOf(Neo4jType.VECTOR_FLOAT32, Neo4jType.VECTOR_INTEGER8, Neo4jType.VECTOR_FLOAT),
            types(document(input))
        )
    }

    @Test
    fun `suggested type is mapped`() {
        assertEquals(Neo4jType.INTEGER, column(document(suggested = "INTEGER16")).suggested)
        assertEquals(Neo4jType.ANY, column(document(suggested = "LIST<ANY>")).suggested)
    }

    @Test
    fun `supported types are mapped and deduplicated keeping the first`() {
        val json =
            document(supported = listOf("FLOAT32", "FLOAT", "STRING", "INTEGER8", "INTEGER32", "LIST<ANY>", "ANY"))
        assertEquals(
            listOf(Neo4jType.FLOAT, Neo4jType.STRING, Neo4jType.INTEGER, Neo4jType.ANY),
            column(json).supported
        )
    }

    @Test
    fun `a list of any encodes the same as any`() {
        val migrated = GraphSpec.Json.encodeToString(decode(document(listOf("LIST<ANY>"))))
        val native = GraphSpec.Json.encodeToString(decode(document(listOf("ANY"), version = "3.0.0")))
        assertEquals(native, migrated)
        assertTrue(!migrated.contains("LIST<ANY>"))
    }

    @Test
    fun `output is stamped with the latest version`() {
        val encoded = GraphSpec.Json.encodeToString(decode(document(listOf("FLOAT32"))))
        assertTrue(encoded.contains("/3.0.0/schema.json"))
        assertTrue(!encoded.contains("\"FLOAT32\""))
    }

    @Test
    fun `a document without removed types is unchanged`() {
        val json = document(
            listOf("STRING", "LIST<STRING>", "VECTOR<FLOAT32>"),
            supported = listOf("STRING", "FLOAT"),
            relationshipType = "STRING"
        )
        assertEquals(
            decode(json.replace("/2.0.0/", "/3.0.0/")),
            decode(json)
        )
        assertEquals(listOf(Neo4jType.STRING, Neo4jType.FLOAT), column(json).supported)
    }

    @Test
    fun `migrates from 1_2_0`() {
        val json = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": { "a": { "properties": { "x": { "name": "x", "type": "INTEGER8" } } } }
            }
        """.trimIndent()
        val model = decode(json)
        assertEquals(Version.LATEST, Version.parseSchemaVersion(model.schema))
        assertEquals(Neo4jType.INTEGER, model.nodes.getValue("a").properties.getValue("x").type)
    }
}
