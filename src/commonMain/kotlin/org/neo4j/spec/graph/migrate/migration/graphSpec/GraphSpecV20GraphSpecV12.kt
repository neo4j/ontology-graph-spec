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
package org.neo4j.spec.graph.migrate.migration.graphSpec

import org.neo4j.spec.graph.codec.schema.SchemaList
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.migrate.Migration
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * The reverse of [GraphSpecV12GraphSpecV20]: writes each property's id as its `name`, moves `identifying_properties` of
 * node and relationship mappings back to `key`, and the `from_node_identifier` and `to_node_identifier` of relationship
 * mappings back to `from_node` and `to_node`, one property per identifier. 1.2.0 can only identify by properties, so a
 * mapping with `identifying_columns` or an identifier with a `node_column` can't be migrated and is rejected. 1.2.0 has
 * no tools, so a document with any tools is rejected too.
 */
class GraphSpecV20GraphSpecV12 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V2_0, toType = Type.GRAPH_SPEC, to = Version.V1_2) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        restorePropertyNames(schema)
        rejectTools(schema.mapOrNull("extensions"), "extensions")
        for ((nodeId, node) in schema.mapOfMapsOrNull("nodes").orEmpty()) {
            rejectTools(node.mapOrNull("extensions"), "nodes", nodeId, "extensions")
        }
        for ((relationshipId, relationship) in schema.mapOfMapsOrNull("relationships").orEmpty()) {
            rejectTools(relationship.mapOrNull("extensions"), "relationships", relationshipId, "extensions")
        }
        val sets = schema.mapOrNull("extensions")?.mapOrNull("data_source_mappings") ?: return schema
        for ((setId, set) in sets.content) {
            val mappings = set as? SchemaList ?: continue
            for ((index, mapping) in mappings.content.withIndex()) {
                if (mapping is SchemaMap) {
                    migrateMapping(
                        mapping,
                        jsonPointerOf("extensions", "data_source_mappings", setId, index)
                    )
                }
            }
        }
        return schema
    }

    private fun restorePropertyNames(schema: SchemaMap) {
        for (entityType in listOf("nodes", "relationships")) {
            val entities = schema.mapOrNull(entityType) ?: continue
            for ((_, entityElement) in entities.content) {
                val entity = entityElement as? SchemaMap ?: continue
                val properties = entity.mapOrNull("properties") ?: continue
                for ((propertyId, propertyElement) in properties.content) {
                    val property = propertyElement as? SchemaMap ?: continue
                    if ("name" !in property) {
                        property["name"] = propertyId
                    }
                }
            }
        }
    }

    private fun rejectTools(extensions: SchemaMap?, vararg path: Any) {
        val tools = extensions?.mapOrNull("tools") ?: return
        val id = tools.content.keys.firstOrNull() ?: return
        throw IllegalArgumentException(
            "Tool ${jsonPointerOf(*path, "tools", id)} can't be expressed in 1.2.0, which has no tools"
        )
    }

    private fun migrateMapping(mapping: SchemaMap, path: String) {
        val type = mapping.stringOrNull("type")
        if (type != "NODE" && type != "RELATIONSHIP") return
        require(mapping.listOrNull("identifying_columns").isNullOrEmpty()) {
            "Mapping $path identifies by columns, which 1.2.0 doesn't support"
        }
        mapping.remove("identifying_columns")
        mapping.remove("key")
        mapping.listOrNull("identifying_properties")?.let {
            mapping.remove("identifying_properties")
            if (it.content.isNotEmpty()) mapping["key"] = it
        }
        if (type == "RELATIONSHIP") {
            migrateIdentifiers(mapping, "from_node", path)
            migrateIdentifiers(mapping, "to_node", path)
        }
    }

    private fun migrateIdentifiers(mapping: SchemaMap, field: String, path: String) {
        val identifiers = mapping.listOfMapsOrNull("${field}_identifier").orEmpty()
        mapping.remove("${field}_identifier")
        require(identifiers.none { it.stringOrNull("node_column") != null }) {
            "Mapping $path ${field}_identifier identifies by a node column, which 1.2.0 doesn't support"
        }
        val properties = schemaMapOf()
        for (identifier in identifiers) {
            properties[identifier.string("node_property")] =
                schemaMapOf("column" to identifier.literal("relationship_column"))
        }
        mapping[field] = if (identifiers.isEmpty()) schemaMapOf() else schemaMapOf("properties" to properties)
    }
}
