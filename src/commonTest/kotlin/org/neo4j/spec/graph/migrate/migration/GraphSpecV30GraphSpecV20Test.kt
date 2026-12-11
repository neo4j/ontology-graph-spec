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
}
