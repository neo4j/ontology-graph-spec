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
package org.neo4j.spec.graph.model.property

import js.objects.Object
import js.objects.Record
import org.neo4j.spec.graph.model.GraphModelJs
import org.neo4j.spec.graph.model.extension.mapping.MappingType
import org.neo4j.spec.graph.model.extension.mapping.NodeMappingJs
import org.neo4j.spec.graph.model.extension.mapping.PropertyMappingJs
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMappingJs
import org.neo4j.spec.graph.model.getOrThrow
import org.neo4j.spec.graph.model.remove

/**
 * Renames a node property by moving it to a new key and updating every reference to it. The property key is the
 * property's name in the database, so renaming the key is what renames the property.
 */
internal fun rekeyNodeProperty(model: GraphModelJs, nodeId: String, propertyId: String, name: String) {
    val node = model.nodes.getOrThrow(nodeId, "Node")
    node.properties.getOrThrow(propertyId, "Property")
    if (name == propertyId) return
    rekeyProperty(node.properties, propertyId, name, "node '$nodeId'")
    for (constraintId in Object.keys(node.constraints)) {
        val constraint = node.constraints[constraintId] ?: continue
        constraint.properties = renameInArray(constraint.properties, propertyId, name)
    }
    for (indexId in Object.keys(node.extensions.indexes)) {
        val index = node.extensions.indexes[indexId] ?: continue
        index.properties = renameInArray(index.properties, propertyId, name)
    }
    for (setId in Object.keys(model.extensions.dataSourceMappings)) {
        for (mapping in model.extensions.dataSourceMappings[setId] ?: emptyArray()) {
            when (mapping.type) {
                MappingType.NODE -> {
                    val nodeMapping = mapping as NodeMappingJs
                    if (nodeMapping.node != nodeId) continue
                    nodeMapping.identifyingProperties = rekeyPropertyMapping(
                        nodeMapping.properties,
                        nodeMapping.identifyingProperties,
                        propertyId,
                        name
                    )
                }
                MappingType.RELATIONSHIP -> {
                    val relationshipMapping = mapping as RelationshipMappingJs
                    val relationship = model.relationships[relationshipMapping.relationship] ?: continue
                    if (relationship.from.node == nodeId) {
                        for (identifier in relationshipMapping.fromNodeIdentifier) {
                            if (identifier.nodeProperty == propertyId) identifier.nodeProperty = name
                        }
                    }
                    if (relationship.to.node == nodeId) {
                        for (identifier in relationshipMapping.toNodeIdentifier) {
                            if (identifier.nodeProperty == propertyId) identifier.nodeProperty = name
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renames a relationship property by moving it to a new key and updating every reference to it.
 */
internal fun rekeyRelationshipProperty(model: GraphModelJs, relationshipId: String, propertyId: String, name: String) {
    val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
    relationship.properties.getOrThrow(propertyId, "Property")
    if (name == propertyId) return
    rekeyProperty(relationship.properties, propertyId, name, "relationship '$relationshipId'")
    for (constraintId in Object.keys(relationship.constraints)) {
        val constraint = relationship.constraints[constraintId] ?: continue
        constraint.properties = renameInArray(constraint.properties, propertyId, name)
    }
    for (indexId in Object.keys(relationship.extensions.indexes)) {
        val index = relationship.extensions.indexes[indexId] ?: continue
        index.properties = renameInArray(index.properties, propertyId, name)
    }
    for (setId in Object.keys(model.extensions.dataSourceMappings)) {
        for (mapping in model.extensions.dataSourceMappings[setId] ?: emptyArray()) {
            if (mapping.type != MappingType.RELATIONSHIP) continue
            val relationshipMapping = mapping as RelationshipMappingJs
            if (relationshipMapping.relationship != relationshipId) continue
            relationshipMapping.identifyingProperties = rekeyPropertyMapping(
                relationshipMapping.properties,
                relationshipMapping.identifyingProperties,
                propertyId,
                name
            )
        }
    }
}

private fun rekeyProperty(properties: Record<String, PropertyJs>, propertyId: String, name: String, owner: String) {
    val property = properties.getOrThrow(propertyId, "Property")
    require(name.isNotBlank()) { "Property name can't be blank" }
    if (properties[name] != null) error("Property '$name' already exists on $owner")
    rekeyInOrder(properties, propertyId, name, "Property")
    property.id = name
}

private fun rekeyPropertyMapping(
    properties: Record<String, PropertyMappingJs>,
    identifyingProperties: Array<String>,
    propertyId: String,
    name: String
): Array<String> {
    if (properties[propertyId] == null) return identifyingProperties
    rekeyInOrder(properties, propertyId, name, "Property mapping")
    return renameInArray(identifyingProperties, propertyId, name)
}

/**
 * Replaces a key without moving it to the end, as removing and re-adding a JS object property would.
 */
private fun <T> rekeyInOrder(values: Record<String, T>, propertyId: String, name: String, entity: String) {
    val entries = Object.keys(values).map { key -> key to values.getOrThrow(key, entity) }
    for ((key, _) in entries) values.remove(key)
    for ((key, value) in entries) values[if (key == propertyId) name else key] = value
}

private fun renameInArray(values: Array<String>, propertyId: String, name: String): Array<String> =
    if (values.any { it == propertyId }) values.map { if (it == propertyId) name else it }.toTypedArray() else values
