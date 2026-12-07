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
package org.neo4j.spec.graph.validate.relationship

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping
import org.neo4j.spec.graph.model.relationship.Relationship
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.jsonPointerOf
import org.neo4j.spec.graph.validate.mapping.hasStructuredDataSource
import org.neo4j.spec.graph.validate.node.findNodeMappings

object RelationshipEndpointMapping : RelationshipValidation {
    override fun validateRelationship(
        model: GraphModel,
        relationshipId: String,
        relationship: Relationship,
        issues: MutableList<Issue>
    ) {
        if (!model.hasStructuredDataSource()) return
        val mappings = findRelationshipMappings(model, relationshipId)
        if (mappings.isEmpty()) {
            issues.add(missingEndpoint("missing_relationship_source_mapping", relationshipId, "source", null))
            issues.add(missingEndpoint("missing_relationship_target_mapping", relationshipId, "target", null))
            return
        }
        for ((mappingId, index, mapping) in mappings) {
            val base = jsonPointerOf("extensions", "data_source_mappings", mappingId, index)
            validateEndpoint(
                model,
                relationshipId,
                relationship.from.node,
                "source",
                mapping.fromNodeIdentifier,
                "$base${jsonPointerOf("from_node_identifier")}",
                issues
            )
            validateEndpoint(
                model,
                relationshipId,
                relationship.to.node,
                "target",
                mapping.toNodeIdentifier,
                "$base${jsonPointerOf("to_node_identifier")}",
                issues
            )
        }
    }

    private fun validateEndpoint(
        model: GraphModel,
        relationshipId: String,
        nodeId: String,
        end: String,
        identifiers: List<IdentifierMapping>,
        path: String,
        issues: MutableList<Issue>
    ) {
        val code = "missing_relationship_${end}_mapping"
        if (identifiers.isEmpty()) {
            issues.add(missingEndpoint(code, relationshipId, end, path))
            return
        }
        val properties = identifiers.mapNotNull { it.nodeProperty }.toSet()
        val columns = identifiers.mapNotNull { it.nodeColumn }.toSet()
        val nodeMappings = findNodeMappings(model, nodeId).map { it.mapping }
        val keys = nodeMappings.map { it.identifyingProperties to properties } +
            nodeMappings.map { it.identifyingColumns to columns }
        val identifying = keys.filter { (key, _) -> key.isNotEmpty() }
        if (identifying.isNotEmpty() && identifying.none { (key, covered) -> key.all { it in covered } }) {
            issues.add(
                Issue(
                    code = code,
                    message = "Relationship '$relationshipId' $end mapping does not cover a key of node '$nodeId'",
                    path = path
                )
            )
        }
    }

    private fun missingEndpoint(code: String, relationshipId: String, end: String, path: String?) = Issue(
        code = code,
        message = "Relationship '$relationshipId' mapping has no $end node mapping",
        path = path ?: jsonPointerOf("relationships", relationshipId)
    )
}
