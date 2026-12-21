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

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.migrate.MigrationPath
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecNoOpMigration
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV12GraphSpecV20
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV20GraphSpecV30
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import kotlin.test.Test
import kotlin.test.assertEquals

class DataModelWrapMigrationTest {

    private val migrations = MigrationPath(GraphSpec.Json.configuration.migrations)

    @Test
    fun `latest graph spec and flat data model 3 migrate directly in both directions`() {
        val graphSpec = "${Type.GRAPH_SPEC}:${Version.LATEST}"
        val dataModel = "${Type.DATA_MODEL}:${Version.DATA_MODEL_V3_0}"

        assertEquals(
            listOf(GraphSpecDataModelV3Migration::class),
            migrations.findPath(graphSpec, dataModel)?.map { it::class }
        )
        assertEquals(
            listOf(DataModelV3GraphSpecMigration::class),
            migrations.findPath(dataModel, graphSpec)?.map { it::class }
        )
        assertEquals(
            listOf(
                GraphSpecV12GraphSpecV20::class,
                GraphSpecV20GraphSpecV30::class,
                GraphSpecNoOpMigration::class,
                GraphSpecDataModelV3Migration::class
            ),
            migrations.findPath("${Type.GRAPH_SPEC}:${Version.V1_2}", dataModel)?.map { it::class }
        )
    }

    @Test
    fun `legacy graph spec upgrades before export and can be requested on import`() {
        val source = GraphSpec.Json.configuration.format.decodeFromString(
            """{"schema":"${Version.schemaUrl(Version.V1_2)}","version":"1","id":"legacy",
                "nodes":{"a":{"labels":{"identifier":"A"},"properties":{"p1":{"name":"size","type":"INTEGER32"}}}},
                "extensions":{"data_source_mappings":{"load":[
                    {"type":"NODE","node":"a","table":"source","properties":{"p1":{"column":"id"}},"key":["p1"]}
                ]}}}"""
        ) as SchemaMap

        val dataModel = migrations.migrate(source, Type.GRAPH_SPEC, Version.DATA_MODEL_V3_0, Type.DATA_MODEL)
        val dataProperty = dataModel.map("graphSchemaRepresentation").map("graphSchema").listOfMaps("nodeLabels")
            .single().listOfMaps("properties").single()
        assertEquals("size", dataProperty.string("token"))
        assertEquals("integer", dataProperty.map("type").string("type"))

        val legacy = migrations.migrate(dataModel, Type.DATA_MODEL, Version.V1_2, Type.GRAPH_SPEC)
        assertEquals(Version.schemaUrl(Version.V1_2), legacy.string("schema"))
        assertEquals("size", legacy.map("nodes").map("a").map("properties").map("size").string("name"))
        val mapping = legacy.map("extensions").map("data_source_mappings").listOfMaps("mapping0").single()
        assertEquals("id", mapping.map("properties").map("size").string("column"))
        assertEquals(listOf("size"), mapping.list("key").map { it.toString() })
    }

    @Test
    fun `latest graph spec migrates directly to the wrapped data model`() {
        val path = migrations.findPath(
            "${Type.GRAPH_SPEC}:${Version.LATEST}",
            "${Type.DATA_MODEL_WRAPPED}:${Version.DATA_MODEL_V3_0}"
        )

        assertEquals(
            listOf(GraphSpecDataModelWrappedMigration::class),
            path?.map { it::class }
        )
    }

    @Test
    fun `wrapped data model 3 unwraps before converting to graph spec latest`() {
        val path = migrations.findPath(
            "${Type.DATA_MODEL_WRAPPED}:${Version.DATA_MODEL_V3_0}",
            "${Type.GRAPH_SPEC}:${Version.LATEST}"
        )

        assertEquals(
            listOf(DataModelUnwrapMigration::class, DataModelV3GraphSpecMigration::class),
            path?.map { it::class }
        )
    }

    @Test
    fun `wrapped data models upgrade through the flat migrations`() {
        val path = migrations.findPath(
            "${Type.DATA_MODEL_WRAPPED}:${Version.DATA_MODEL_V2_4}",
            "${Type.DATA_MODEL_WRAPPED}:${Version.DATA_MODEL_V3_0}"
        )

        assertEquals(
            listOf(DataModelUnwrapMigration::class, DataModelV2V3Migration::class, DataModelWrapMigration::class),
            path?.map { it::class }
        )
    }

    @Test
    fun `unwrap then wrap keeps the envelope fields`() {
        val wrapped = schemaMapOf(
            "version" to "1.2.3",
            "dataModel" to schemaMapOf("version" to "3.0.0"),
            "visualisation" to schemaMapOf("nodes" to emptyList<Any>()),
            "description" to "a description"
        )

        val result = DataModelWrapMigration().migrate(
            DataModelUnwrapMigration(Version.DATA_MODEL_V3_0).migrate(wrapped)
        )

        assertEquals(Version.DATA_MODEL_WRAPPED_V3_0, result.string("version"))
        assertEquals("a description", result.string("description"))
        assertEquals(setOf("version", "dataModel", "visualisation", "description"), result.keys)
    }
}
