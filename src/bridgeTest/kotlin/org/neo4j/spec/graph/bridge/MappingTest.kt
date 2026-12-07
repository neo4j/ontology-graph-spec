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
package org.neo4j.spec.graph.bridge

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class MappingTest {

    private val input = """{
            "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
            "version": "1",
            "id": "test",
            "nodes": { "n": { "properties": { "id": { "type": "STRING" } } } },
            "extensions": {
                "data_source_mappings": {
                    "load": [
                        {
                            "type": "NODE",
                            "node": "n",
                            "table": "t",
                            "properties": { "id": { "column": "id_col" } },
                            "identifying_properties": ["id"]
                        }
                    ]
                }
            }
        }
    """.trimIndent()

    @Test
    fun testConvertToColumns() {
        val result = convertMappingIdentificationContent(input, "columns")
        assertContains(result, "\"identifying_columns\":[\"id_col\"]")
    }

    @Test
    fun testConvertFailure() {
        val columns = convertMappingIdentificationContent(input, "columns")
            .replace("\"identifying_columns\":[\"id_col\"]", "\"identifying_columns\":[\"other\"]")
        val error =
            assertFailsWith<IllegalArgumentException> { convertMappingIdentificationContent(columns, "properties") }
        assertContains(error.message!!, "Column 'other'")
    }

    @Test
    fun testUnknownTarget() {
        assertFailsWith<IllegalArgumentException> { convertMappingIdentificationContent(input, "labels") }
    }
}
