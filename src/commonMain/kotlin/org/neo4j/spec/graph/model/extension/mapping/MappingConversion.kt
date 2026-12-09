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
package org.neo4j.spec.graph.model.extension.mapping

import kotlinx.serialization.json.Json
import org.neo4j.spec.graph.model.GraphModel

/**
 * Converts the node and relationship mappings of a model between identification by properties and by columns, see
 * [GraphModel.convertMappingIdentification].
 */
internal object MappingConversion {
    private val json = Json { ignoreUnknownKeys = true }

    fun convert(model: GraphModel, target: MappingIdentification): GraphModel {
        val copy = json.decodeFromJsonElement(
            GraphModel.serializer(),
            json.encodeToJsonElement(GraphModel.serializer(), model)
        )
        for ((setId, mappings) in copy.extensions.dataSourceMappings) {
            val nodeMappings = mappings.filterIsInstance<NodeMapping>()
            for ((index, mapping) in mappings.withIndex()) {
                val at = "mapping $index of '$setId'"
                when (mapping) {
                    is NodeMapping ->
                        convertIdentifying(
                            mapping.properties,
                            mapping.identifyingProperties,
                            mapping.identifyingColumns,
                            target,
                            at
                        )
                    is RelationshipMapping -> {
                        convertIdentifying(
                            mapping.properties,
                            mapping.identifyingProperties,
                            mapping.identifyingColumns,
                            target,
                            at
                        )
                        val relationship = copy.relationships[mapping.relationship]
                        convertIdentifiers(
                            mapping.fromNodeIdentifier,
                            relationship?.from?.node,
                            nodeMappings,
                            target,
                            at
                        )
                        convertIdentifiers(mapping.toNodeIdentifier, relationship?.to?.node, nodeMappings, target, at)
                    }
                    else -> {}
                }
            }
        }
        return copy
    }

    private fun convertIdentifying(
        properties: Map<String, PropertyMapping>,
        identifyingProperties: MutableList<String>,
        identifyingColumns: MutableList<String>,
        target: MappingIdentification,
        at: String
    ) {
        when (target) {
            MappingIdentification.COLUMNS -> {
                val columns = identifyingProperties.map { column(properties, it, at) }
                identifyingProperties.clear()
                columns.filterNotTo(identifyingColumns) { it in identifyingColumns }
            }
            MappingIdentification.PROPERTIES -> {
                val ids = identifyingColumns.map { property(properties, it, at) }
                identifyingColumns.clear()
                ids.filterNotTo(identifyingProperties) { it in identifyingProperties }
            }
        }
    }

    private fun convertIdentifiers(
        identifiers: List<IdentifierMapping>,
        nodeId: String?,
        nodeMappings: List<NodeMapping>,
        target: MappingIdentification,
        at: String
    ) {
        val pending = identifiers.filter {
            if (target == MappingIdentification.COLUMNS) it.nodeProperty != null else it.nodeColumn != null
        }
        if (pending.isEmpty()) return
        val candidates = nodeMappings.filter { it.node == nodeId }
        val node = candidates.singleOrNull() ?: throw MappingConversionException(
            "The end node '$nodeId' of $at has ${candidates.size} node mappings in the same set, expected exactly one"
        )
        for (identifier in pending) {
            when (target) {
                MappingIdentification.COLUMNS -> {
                    identifier.nodeColumn = column(node.properties, identifier.nodeProperty!!, "node '$nodeId' in $at")
                    identifier.nodeProperty = null
                }
                MappingIdentification.PROPERTIES -> {
                    identifier.nodeProperty =
                        property(node.properties, identifier.nodeColumn!!, "node '$nodeId' in $at")
                    identifier.nodeColumn = null
                }
            }
        }
    }

    private fun column(properties: Map<String, PropertyMapping>, property: String, at: String): String =
        properties[property]?.column
            ?: throw MappingConversionException("Property '$property' of $at isn't mapped to a column")

    private fun property(properties: Map<String, PropertyMapping>, column: String, at: String): String =
        properties.entries.firstOrNull { it.value.column == column }?.key
            ?: throw MappingConversionException("Column '$column' of $at isn't mapped to a property")
}
