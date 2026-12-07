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
package org.neo4j.spec.graph.validate.mapping

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * Each identifier matching the end node of a relationship mapping sets exactly one of `node_property` and
 * `node_column`, and a `node_property` is a property of that end node.
 */
object MappingNodeIdentifier : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                if (mapping !is RelationshipMapping) continue
                val relationship = model.relationships[mapping.relationship]
                val ends = listOf(
                    Triple("from_node_identifier", mapping.fromNodeIdentifier, relationship?.from?.node),
                    Triple("to_node_identifier", mapping.toNodeIdentifier, relationship?.to?.node)
                )
                for ((field, identifiers, nodeId) in ends) {
                    for ((i, identifier) in identifiers.withIndex()) {
                        val path = arrayOf<Any>("extensions", "data_source_mappings", listId, index, field, i)
                        validateIdentifier(model, mapping.relationship, nodeId, identifier, path, issues)
                    }
                }
            }
        }
    }

    private fun validateIdentifier(
        model: GraphModel,
        relationshipId: String,
        nodeId: String?,
        identifier: IdentifierMapping,
        path: Array<Any>,
        issues: MutableList<Issue>
    ) {
        if ((identifier.nodeProperty == null) == (identifier.nodeColumn == null)) {
            issues.add(
                Issue(
                    code = "invalid_mapping_node_identifier",
                    message = "A node identifier of a '$relationshipId' mapping must set exactly one of " +
                        "node_property and node_column",
                    path = jsonPointerOf(*path),
                    details = mapOf("relationship" to relationshipId)
                )
            )
            return
        }
        val propertyId = identifier.nodeProperty ?: return
        val node = nodeId?.let { model.nodes[it] } ?: return
        if (propertyId !in node.properties) {
            issues.add(
                Issue(
                    code = "unknown_mapping_node_identifier_property",
                    message = "Node identifier property '$propertyId' is not a property of node '$nodeId'",
                    path = jsonPointerOf(*path, "node_property"),
                    details = mapOf("node" to nodeId, "property" to propertyId)
                )
            )
        }
    }
}
