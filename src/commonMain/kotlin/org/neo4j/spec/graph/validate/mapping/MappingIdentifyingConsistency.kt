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
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * Relationship mappings match nodes by the identifying properties or columns of the node, so every mapping of a node
 * must use the same ones, whichever table backs it. Likewise every mapping of a relationship. The first mapping, in
 * mapping set then list order, fixes them and each later mapping with different `identifying_properties` or
 * `identifying_columns` is reported, ignoring order. Node mappings without any are skipped, they are reported by
 * `missing_node_mapping_key`.
 */
object MappingIdentifyingConsistency : Validation {
    private class Identifying(val properties: Set<String>, val columns: Set<String>, val base: Array<Any>)

    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        val nodes = LinkedHashMap<String, MutableList<Identifying>>()
        val relationships = LinkedHashMap<String, MutableList<Identifying>>()
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                val base = arrayOf<Any>("extensions", "data_source_mappings", listId, index)
                when (mapping) {
                    is NodeMapping -> {
                        val identifying = Identifying(
                            mapping.identifyingProperties.toSet(),
                            mapping.identifyingColumns.toSet(),
                            base
                        )
                        if (identifying.properties.isNotEmpty() || identifying.columns.isNotEmpty()) {
                            nodes.getOrPut(mapping.node) { mutableListOf() }.add(identifying)
                        }
                    }
                    is RelationshipMapping -> relationships.getOrPut(mapping.relationship) { mutableListOf() }.add(
                        Identifying(mapping.identifyingProperties.toSet(), mapping.identifyingColumns.toSet(), base)
                    )
                    else -> {}
                }
            }
        }
        for ((nodeId, found) in nodes) {
            report("inconsistent_node_mapping_key", "node", nodeId, found, issues)
        }
        for ((relationshipId, found) in relationships) {
            report("inconsistent_relationship_mapping_key", "relationship", relationshipId, found, issues)
        }
    }

    private fun report(code: String, kind: String, id: String, found: List<Identifying>, issues: MutableList<Issue>) {
        val first = found.first()
        for (other in found.drop(1)) {
            for ((field, same) in listOf(
                "identifying_properties" to (other.properties == first.properties),
                "identifying_columns" to (other.columns == first.columns)
            )) {
                if (same) continue
                issues.add(
                    Issue(
                        code = code,
                        message = "Every mapping of $kind '$id' must have the same $field as its first mapping",
                        path = jsonPointerOf(*other.base, field),
                        details = mapOf(kind to id)
                    )
                )
            }
        }
    }
}
