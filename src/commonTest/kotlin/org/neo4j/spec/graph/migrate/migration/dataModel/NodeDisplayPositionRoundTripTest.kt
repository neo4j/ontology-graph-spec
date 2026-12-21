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
import org.neo4j.spec.graph.model.Version
import kotlin.test.Test
import kotlin.test.assertEquals

class NodeDisplayPositionRoundTripTest {
    private val gsToFlat = GraphSpecDataModelV3Migration()
    private val gsToWrapped = GraphSpecDataModelWrappedMigration()
    private val unwrap = DataModelUnwrapMigration(Version.DATA_MODEL_V3_0)
    private val dm3ToGs = DataModelV3GraphSpecMigration()

    private fun graphSpecWithDisplay(): SchemaMap = schemaMapOf(
        "version" to "1.0.0",
        "nodes" to
            schemaMapOf(
                "n1" to
                    schemaMapOf(
                        "labels" to schemaMapOf("identifier" to "Person"),
                        "extensions" to schemaMapOf("display" to schemaMapOf("x" to 12.3, "y" to 45.6))
                    )
            )
    )

    private fun dataModelWithVisualisation(): SchemaMap = schemaMapOf(
        "version" to Version.DATA_MODEL_V3_0,
        "graphSchemaRepresentation" to
            schemaMapOf(
                "version" to "1.0.0",
                "graphSchema" to
                    schemaMapOf(
                        "nodeLabels" to
                            listOf(
                                schemaMapOf(
                                    "\$id" to "nl:0",
                                    "token" to "Person",
                                    "properties" to emptyList<Any>()
                                )
                            ),
                        "relationshipTypes" to emptyList<Any>(),
                        "nodeObjectTypes" to
                            listOf(
                                schemaMapOf("\$id" to "n1", "labels" to listOf(schemaMapOf("\$ref" to "#nl:0")))
                            ),
                        "relationshipObjectTypes" to emptyList<Any>(),
                        "constraints" to emptyList<Any>(),
                        "indexes" to emptyList<Any>()
                    )
            ),
        "graphMappingRepresentation" to
            schemaMapOf(
                "dataSourceSchema" to
                    schemaMapOf("type" to null, "tableSchemas" to emptyList<Any>()),
                "nodeMappings" to emptyList<Any>(),
                "relationshipMappings" to emptyList<Any>()
            ),
        "visualisation" to
            schemaMapOf(
                "nodes" to
                    listOf(
                        schemaMapOf("id" to "#n1", "position" to schemaMapOf("x" to 12.3, "y" to 45.6))
                    )
            )
    )

    @Test
    fun `gs to dm3 to gs round-trip preserves node display x and y via flat migration`() {
        val display =
            graphSpecWithDisplay()
                .let(gsToFlat::migrate)
                .let(dm3ToGs::migrate)
                .mapOfMaps("nodes")
                .getValue("n1")
                .map("extensions")
                .map("display")

        assertEquals("12.3", display.string("x"))
        assertEquals("45.6", display.string("y"))
    }

    @Test
    fun `gs to dm3 to gs round-trip preserves node display x and y via wrapped migration`() {
        val display =
            graphSpecWithDisplay()
                .let(gsToWrapped::migrate)
                .let(unwrap::migrate)
                .let(dm3ToGs::migrate)
                .mapOfMaps("nodes")
                .getValue("n1")
                .map("extensions")
                .map("display")

        assertEquals("12.3", display.string("x"))
        assertEquals("45.6", display.string("y"))
    }

    @Test
    fun `dm3 to gs to dm3 round-trip preserves node visualisation positions`() {
        val visualisation =
            dataModelWithVisualisation()
                .let(dm3ToGs::migrate)
                .let(gsToFlat::migrate)
                .map("visualisation")
                .listOfMaps("nodes")
                .single()
                .map("position")

        assertEquals("12.3", visualisation.string("x"))
        assertEquals("45.6", visualisation.string("y"))
    }
}
