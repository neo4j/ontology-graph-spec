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
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * The key of a node mapping identifies the node so may only contain the node's own properties.
 */
object NodeMappingKeyProperties : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                if (mapping !is NodeMapping) {
                    continue
                }
                val node = model.nodes[mapping.node] ?: continue
                for ((keyIndex, propertyId) in mapping.key.withIndex()) {
                    if (!node.properties.containsKey(propertyId)) {
                        issues.add(
                            Issue(
                                code = "invalid_node_mapping_key",
                                message = "Mapping key '$propertyId' is not a property of node '${mapping.node}'",
                                path = jsonPointerOf(
                                    "extensions",
                                    "data_source_mappings",
                                    listId,
                                    index,
                                    "key",
                                    keyIndex
                                ),
                                details = mapOf("node" to mapping.node, "property" to propertyId)
                            )
                        )
                    }
                }
            }
        }
    }
}
