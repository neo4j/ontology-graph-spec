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
package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MappingFileFilterRoundTripTest {
    private val toGraphSpec = DataModelV3GraphSpecMigration()
    private val toDataModel = GraphSpecDataModelV3Migration()

    private fun dataModel(): SchemaMap = schemaMapOf(
        "version" to "3.0.0",
        "graphSchemaRepresentation" to schemaMapOf(
            "version" to "1.0.0",
            "graphSchema" to schemaMapOf(
                "nodeLabels" to
                    listOf(schemaMapOf("\$id" to "nl:1", "token" to "User", "properties" to emptyList<Any>())),
                "relationshipTypes" to
                    listOf(schemaMapOf("\$id" to "rt:1", "token" to "KNOWS", "properties" to emptyList<Any>())),
                "nodeObjectTypes" to listOf(
                    schemaMapOf("\$id" to "n:1", "labels" to listOf(mapOf("\$ref" to "#nl:1")))
                ),
                "relationshipObjectTypes" to listOf(
                    schemaMapOf(
                        "\$id" to "r:1",
                        "type" to mapOf("\$ref" to "#rt:1"),
                        "from" to mapOf("\$ref" to "#n:1"),
                        "to" to mapOf("\$ref" to "#n:1")
                    )
                ),
                "constraints" to emptyList<Any>(),
                "indexes" to emptyList<Any>()
            )
        ),
        "graphMappingRepresentation" to schemaMapOf(
            "dataSourceSchema" to schemaMapOf("type" to "local", "tableSchemas" to emptyList<Any>()),
            "nodeMappings" to listOf(
                schemaMapOf(
                    "node" to mapOf("\$ref" to "#n:1"),
                    "tableName" to "users",
                    "mappingFilter" to schemaMapOf("fieldName" to "active", "exactMatch" to "true"),
                    "propertyMappings" to emptyList<Any>()
                ),
                schemaMapOf(
                    "node" to mapOf("\$ref" to "#n:1"),
                    "tableName" to "plain",
                    "propertyMappings" to emptyList<Any>()
                )
            ),
            "relationshipMappings" to listOf(
                schemaMapOf(
                    "relationship" to mapOf("\$ref" to "#r:1"),
                    "tableName" to "knows",
                    "mappingFilter" to schemaMapOf("fieldName" to "since", "exactMatch" to "2020"),
                    "propertyMappings" to emptyList<Any>()
                )
            )
        ),
        "configurations" to schemaMapOf("idsToIgnore" to emptyList<Any>())
    )

    @Test
    fun `file filters become custom data on mappings`() {
        val mappings = toGraphSpec.migrate(dataModel())
            .map("extensions").map("data_source_mappings").listOfMaps("mapping0")
        val filter = mappings[0].map("custom").map("file_filter")
        assertEquals("active", filter.string("fieldName"))
        assertEquals("true", filter.string("exactMatch"))
        assertNull(mappings[1].mapOrNull("custom"))
        assertEquals("since", mappings[2].map("custom").map("file_filter").string("fieldName"))
    }

    @Test
    fun `file filters survive a round trip`() {
        val result = toDataModel.migrate(toGraphSpec.migrate(dataModel())).map("graphMappingRepresentation")
        val node = result.listOfMaps("nodeMappings")
        assertEquals(
            "active",
            node.first {
                it.string("tableName") == "users"
            }.map("mappingFilter").string("fieldName")
        )
        assertNull(node.first { it.string("tableName") == "plain" }.mapOrNull("mappingFilter"))
        val rel = result.listOfMaps("relationshipMappings").single()
        assertEquals("2020", rel.map("mappingFilter").string("exactMatch"))
    }
}
