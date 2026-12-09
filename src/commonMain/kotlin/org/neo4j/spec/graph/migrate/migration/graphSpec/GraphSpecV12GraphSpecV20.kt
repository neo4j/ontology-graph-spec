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
 * Drops the `name` of properties, whose id is their name in 2.0.0. A name that differs from the property id is
 * rejected, as there is nowhere to keep it.
 *
 * Moves the deprecated `key` of node and relationship mappings to `identifying_properties`, and the deprecated
 * `from_node` and `to_node` of relationship mappings to `from_node_identifier` and `to_node_identifier`, one identifier
 * per property. The `label` of a target mapping was never used and is dropped.
 */
class GraphSpecV12GraphSpecV20 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V1_2, toType = Type.GRAPH_SPEC, to = Version.V2_0) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        migrateProperties(schema)
        val sets = schema.mapOrNull("extensions")?.mapOrNull("data_source_mappings") ?: return schema
        for (set in sets.values) {
            val mappings = set as? SchemaList ?: continue
            for (mapping in mappings.content) {
                if (mapping is SchemaMap) migrateMapping(mapping)
            }
        }
        return schema
    }

    private fun migrateProperties(schema: SchemaMap) {
        for (entityType in listOf("nodes", "relationships")) {
            val entities = schema.mapOrNull(entityType) ?: continue
            for ((entityId, entityElement) in entities.content) {
                val entity = entityElement as? SchemaMap ?: continue
                val properties = entity.mapOrNull("properties") ?: continue
                for ((propertyId, propertyElement) in properties.content) {
                    val property = propertyElement as? SchemaMap ?: continue
                    val name = property.stringOrNull("name")
                    if (name != null) {
                        val path = jsonPointerOf(entityType, entityId, "properties", propertyId, "name")
                        require(name == propertyId) {
                            "Property '$propertyId' at $path has name '$name', but in 2.0.0 a property's id is its name"
                        }
                    }
                    property.remove("name")
                }
            }
        }
    }

    private fun migrateMapping(mapping: SchemaMap) {
        val type = mapping.stringOrNull("type")
        if (type != "NODE" && type != "RELATIONSHIP") return
        val key = mapping.listOrNull("key")
        if (key != null) {
            mapping.remove("key")
            if (key.content.isNotEmpty() && "identifying_properties" !in mapping) {
                mapping["identifying_properties"] = key
            }
        }
        if (type == "RELATIONSHIP") {
            migrateTarget(mapping, "from_node")
            migrateTarget(mapping, "to_node")
        }
    }

    private fun migrateTarget(mapping: SchemaMap, field: String) {
        val target = mapping.mapOrNull(field) ?: return
        mapping.remove(field)
        val identifiers = target.mapOfMapsOrNull("properties").orEmpty().map { (property, column) ->
            schemaMapOf("node_property" to property, "relationship_column" to column.literal("column"))
        }
        if (identifiers.isNotEmpty() && "${field}_identifier" !in mapping) {
            mapping["${field}_identifier"] = identifiers
        }
    }
}
