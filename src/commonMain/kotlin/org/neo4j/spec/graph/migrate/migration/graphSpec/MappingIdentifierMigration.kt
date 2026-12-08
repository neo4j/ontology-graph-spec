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

/**
 * Moves the deprecated `key` of node and relationship mappings to `identifying_properties`, and the deprecated
 * `from_node` and `to_node` of relationship mappings to `from_node_identifier` and `to_node_identifier`, one identifier
 * per property. The `label` of a target mapping was never used and is dropped.
 */
class MappingIdentifierMigration :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V1_2, toType = Type.GRAPH_SPEC, to = Version.V1_3) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        val sets = schema.mapOrNull("extensions")?.mapOrNull("data_source_mappings") ?: return schema
        for (set in sets.values) {
            val mappings = set as? SchemaList ?: continue
            for (mapping in mappings.content) {
                if (mapping is SchemaMap) migrateMapping(mapping)
            }
        }
        return schema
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
