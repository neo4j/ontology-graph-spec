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

import org.neo4j.spec.graph.codec.schema.SchemaElement
import org.neo4j.spec.graph.codec.schema.SchemaList
import org.neo4j.spec.graph.codec.schema.SchemaLiteral
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.migrate.Migration
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version

/**
 * Re-keys properties by their `name`, which is the property id in 2.0.0, rewriting every reference to them. A name
 * that is absent or blank keeps the property id. Two properties whose names collide are rejected.
 *
 * Moves the deprecated `key` of node and relationship mappings to `identifying_properties`, and the deprecated
 * `from_node` and `to_node` of relationship mappings to `from_node_identifier` and `to_node_identifier`, one identifier
 * per property. The `label` of a target mapping was never used and is dropped.
 */
class GraphSpecV12GraphSpecV20 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V1_2, toType = Type.GRAPH_SPEC, to = Version.V2_0) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        val renames = migrateProperties(schema)
        migrateMappingReferences(schema, renames)
        val sets = schema.mapOrNull("extensions")?.mapOrNull("data_source_mappings") ?: return schema
        for (set in sets.values) {
            val mappings = set as? SchemaList ?: continue
            for (mapping in mappings.content) {
                if (mapping is SchemaMap) migrateMapping(mapping)
            }
        }
        return schema
    }

    private class PropertyRenames(
        val nodes: Map<String, Map<String, String>>,
        val relationships: Map<String, Map<String, String>>
    )

    private fun migrateProperties(schema: SchemaMap) = PropertyRenames(
        migrateEntityProperties(schema, "nodes"),
        migrateEntityProperties(schema, "relationships")
    )

    private fun migrateEntityProperties(schema: SchemaMap, entityType: String): Map<String, Map<String, String>> {
        val entities = schema.mapOrNull(entityType) ?: return emptyMap()
        val renames = mutableMapOf<String, Map<String, String>>()
        for ((entityId, entityElement) in entities.content) {
            val entity = entityElement as? SchemaMap ?: continue
            val properties = entity.mapOrNull("properties") ?: continue
            val rekeyed = linkedMapOf<String, SchemaElement>()
            val owners = mutableMapOf<String, String>()
            val rename = mutableMapOf<String, String>()
            for ((propertyId, propertyElement) in properties.content) {
                val property = propertyElement as? SchemaMap
                if (property == null) {
                    rekeyed[propertyId] = propertyElement
                    continue
                }
                val name = property.stringOrNull("name")?.takeUnless { it.isBlank() }
                property.remove("name")
                val newId = name ?: propertyId
                val previous = owners.put(newId, propertyId)
                require(previous == null) {
                    "Properties '$previous' and '$propertyId' on $entityType '$entityId' both use the name '$newId'"
                }
                rekeyed[newId] = property
                if (newId != propertyId) rename[propertyId] = newId
            }
            properties.content.clear()
            properties.content.putAll(rekeyed)
            rekeyEntityReferences(entity, rename)
            renames[entityId] = rename
        }
        return renames
    }

    private fun rekeyEntityReferences(entity: SchemaMap, renames: Map<String, String>) {
        if (renames.isEmpty()) return
        entity.mapOrNull("constraints")?.content?.values.orEmpty()
            .filterIsInstance<SchemaMap>()
            .forEach { element -> element.listOrNull("properties")?.let { rekeyList(it, renames) } }
        entity.mapOrNull("extensions")?.mapOrNull("indexes")?.content?.values.orEmpty()
            .filterIsInstance<SchemaMap>()
            .forEach { element -> element.listOrNull("properties")?.let { rekeyList(it, renames) } }
    }

    private fun migrateMappingReferences(schema: SchemaMap, renames: PropertyRenames) {
        val sets = schema.mapOrNull("extensions")?.mapOrNull("data_source_mappings") ?: return
        val relationships = schema.mapOfMapsOrNull("relationships").orEmpty()
        for (set in sets.values) {
            val mappings = set as? SchemaList ?: continue
            for (mappingElement in mappings.content) {
                val mapping = mappingElement as? SchemaMap ?: continue
                when (mapping.stringOrNull("type")) {
                    "NODE" -> {
                        val entityId = mapping.stringOrNull("node") ?: continue
                        rekeyMapping(mapping, renames.nodes[entityId].orEmpty())
                    }
                    "RELATIONSHIP" -> {
                        val entityId = mapping.stringOrNull("relationship") ?: continue
                        rekeyMapping(mapping, renames.relationships[entityId].orEmpty())
                        val relationship = relationships[entityId]
                        val from = renames.nodes[relationshipNode(relationship, "from")].orEmpty()
                        val to = renames.nodes[relationshipNode(relationship, "to")].orEmpty()
                        rekeyTarget(mapping, "from_node", from)
                        rekeyTarget(mapping, "to_node", to)
                        rekeyIdentifiers(mapping, "from_node_identifier", from)
                        rekeyIdentifiers(mapping, "to_node_identifier", to)
                    }
                }
            }
        }
    }

    private fun relationshipNode(relationship: SchemaMap?, end: String): String =
        relationship?.mapOrNull(end)?.stringOrNull("node")?.removePrefix("#").orEmpty()

    private fun rekeyMapping(mapping: SchemaMap, renames: Map<String, String>) {
        if (renames.isEmpty()) return
        mapping.mapOrNull("properties")?.let { rekeyMapKeys(it, renames) }
        mapping.listOrNull("key")?.let { rekeyList(it, renames) }
        mapping.listOrNull("identifying_properties")?.let { rekeyList(it, renames) }
    }

    private fun rekeyTarget(mapping: SchemaMap, field: String, renames: Map<String, String>) {
        if (renames.isEmpty()) return
        mapping.mapOrNull(field)?.mapOrNull("properties")?.let { rekeyMapKeys(it, renames) }
    }

    private fun rekeyIdentifiers(mapping: SchemaMap, field: String, renames: Map<String, String>) {
        if (renames.isEmpty()) return
        mapping.listOfMapsOrNull(field)?.forEach { identifier ->
            val property = identifier.stringOrNull("node_property") ?: return@forEach
            renames[property]?.let { identifier["node_property"] = it }
        }
    }

    private fun rekeyMapKeys(map: SchemaMap, renames: Map<String, String>) {
        val rekeyed = linkedMapOf<String, SchemaElement>()
        for ((key, value) in map.content) rekeyed[renames[key] ?: key] = value
        map.content.clear()
        map.content.putAll(rekeyed)
    }

    private fun rekeyList(list: SchemaList, renames: Map<String, String>) {
        for ((index, element) in list.content.withIndex()) {
            val literal = element as? SchemaLiteral ?: continue
            val newId = renames[literal.string] ?: continue
            list.content[index] = SchemaLiteral(newId, literal.identifier, literal.isString)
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
