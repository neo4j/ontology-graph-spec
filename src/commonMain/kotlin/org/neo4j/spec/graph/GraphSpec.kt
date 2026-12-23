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
@file:JvmName("GraphSpecs")
@file:JvmMultifileClass

package org.neo4j.spec.graph

import org.neo4j.spec.graph.codec.format.Format
import org.neo4j.spec.graph.codec.format.JsonFormat
import org.neo4j.spec.graph.codec.format.YamlFormat
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.migrate.MigrationPath
import org.neo4j.spec.graph.migrate.migration.dataModel.DataModelUnwrapMigration
import org.neo4j.spec.graph.migrate.migration.dataModel.DataModelV2V3Migration
import org.neo4j.spec.graph.migrate.migration.dataModel.DataModelV3GraphSpecMigration
import org.neo4j.spec.graph.migrate.migration.dataModel.DataModelWrapMigration
import org.neo4j.spec.graph.migrate.migration.dataModel.GraphSpecDataModelV3Migration
import org.neo4j.spec.graph.migrate.migration.dataModel.GraphSpecDataModelWrappedMigration
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecNoOpMigration
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV12GraphSpecV20
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV20GraphSpecV12
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV20GraphSpecV30
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV30GraphSpecV20
import org.neo4j.spec.graph.migrate.migration.graphSpec.GraphSpecV31GraphSpecV30
import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import kotlin.js.JsExport
import kotlin.jvm.JvmMultifileClass
import kotlin.jvm.JvmName
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

@JsExport
sealed class GraphSpec(val configuration: GraphSpecConfig) {
    private val path = MigrationPath(configuration.migrations)

    @JvmOverloads
    fun encodeToString(
        model: GraphModel,
        targetType: String = Type.GRAPH_SPEC,
        targetVersion: String = Version.LATEST
    ): String {
        if (targetType != Type.GRAPH_SPEC) { // Migrations expect longhand graph spec models.
            model.longhand()
        }
        if (!path.requiresMigration(model.specVersion(), Type.GRAPH_SPEC, targetVersion, targetType)) {
            return configuration.format.encodeModelToString(model)
        }
        val schema = configuration.format.encodeToSchema(model)
        var map = schema as? SchemaMap ?: error("Schema format expected")
        map = path.migrate(map, Type.GRAPH_SPEC, targetVersion, targetType)
        return configuration.format.encodeToString(map)
    }

    @JvmOverloads
    fun decodeFromString(content: String, type: String = Type.GRAPH_SPEC): GraphModel {
        val graphModel = decodeModel(content, type)
        graphModel.longhand()
        return graphModel
    }

    private fun decodeModel(content: String, type: String): GraphModel {
        if (type == Type.GRAPH_SPEC) {
            val model = try {
                configuration.format.decodeModelFromString(content)
            } catch (e: Exception) {
                if (!isOlderVersion(content)) throw e
                // An older document can hold values the current model rejects, such as types removed since, so it
                // is migrated before it is decoded.
                null
            }
            if (model != null && !path.requiresMigration(model.specVersion(), type, Version.LATEST, Type.GRAPH_SPEC)) {
                return model
            }
        }
        val schema = configuration.format.decodeFromString(content)
        var map = schema as? SchemaMap ?: error("Schema format expected")
        map = path.migrate(map, type, Version.LATEST, Type.GRAPH_SPEC)
        return configuration.format.decodeFromSchema(map)
    }

    private fun isOlderVersion(content: String): Boolean = try {
        val schema = (configuration.format.decodeFromString(content) as? SchemaMap)?.stringOrNull("schema")
        schema != null && Version.parseSchemaVersion(schema) != Version.LATEST
    } catch (_: Exception) {
        false
    }

    object Json : GraphSpec(defaultConfig(JsonFormat.default))

    object Yaml : GraphSpec(defaultConfig(YamlFormat.default))

    /**
     * Static accessors for the default instances, so Java can call `GraphSpec.getJson()` rather than
     * `GraphSpec.Json.INSTANCE`.
     */
    companion object {
        @JsExport.Ignore
        @JvmStatic
        val json: GraphSpec
            get() = Json

        @JsExport.Ignore
        @JvmStatic
        val yaml: GraphSpec
            get() = Yaml
    }
}

fun defaultConfig(format: Format): GraphSpecConfig {
    val builder = GraphSpecConfig.Builder(format)
    builder.migrate(DataModelV2V3Migration(Version.DATA_MODEL_V2_3))
    builder.migrate(DataModelV2V3Migration(Version.DATA_MODEL_V2_4))
    builder.migrate(DataModelV3GraphSpecMigration())
    builder.migrate(GraphSpecDataModelV3Migration())
    builder.migrate(GraphSpecDataModelWrappedMigration())
    builder.migrate(DataModelUnwrapMigration(Version.DATA_MODEL_V2_3))
    builder.migrate(DataModelUnwrapMigration(Version.DATA_MODEL_V2_4))
    builder.migrate(DataModelUnwrapMigration(Version.DATA_MODEL_V3_0))
    builder.migrate(DataModelWrapMigration())
    builder.migrate(GraphSpecNoOpMigration(Version.V1, Version.V1_1))
    builder.migrate(GraphSpecNoOpMigration(Version.V1_1, Version.V1_2))
    builder.migrate(GraphSpecV12GraphSpecV20())
    builder.migrate(GraphSpecV20GraphSpecV30())
    builder.migrate(GraphSpecNoOpMigration(Version.V3_0, Version.V3_1))
    builder.migrate(GraphSpecNoOpMigration(Version.V1_2, Version.V1_1))
    builder.migrate(GraphSpecNoOpMigration(Version.V1_1, Version.V1))
    builder.migrate(GraphSpecV20GraphSpecV12())
    builder.migrate(GraphSpecV30GraphSpecV20())
    builder.migrate(GraphSpecV31GraphSpecV30())
    return builder.build()
}

private fun GraphModel.specVersion() = Version.parseSchemaVersion(schema)

private class GraphSpecImpl(configuration: GraphSpecConfig) : GraphSpec(configuration)

fun GraphSpec(from: GraphSpec = GraphSpec.Json, builderAction: GraphSpecConfig.Builder.() -> Unit): GraphSpec {
    val builder = GraphSpecConfig.Builder(from.configuration)
    builder.builderAction()
    val conf = builder.build()
    return GraphSpecImpl(conf)
}
