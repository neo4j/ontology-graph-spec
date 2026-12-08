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
 * The `key` of node and relationship mappings and the `from_node` and `to_node` of relationship mappings are deprecated
 * and only read from documents of older versions, which are migrated to `identifying_properties`,
 * `from_node_identifier` and `to_node_identifier`. A field still set after migration is ignored by every other check,
 * so it is reported with the field which replaces it.
 */
@Suppress("DEPRECATION")
object MappingDeprecatedFields : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                val base = arrayOf<Any>("extensions", "data_source_mappings", listId, index)
                when (mapping) {
                    is NodeMapping -> report(mapping.key.isNotEmpty(), "key", "identifying_properties", base, issues)
                    is RelationshipMapping -> {
                        report(mapping.key.isNotEmpty(), "key", "identifying_properties", base, issues)
                        report(mapping.fromNode != null, "from_node", "from_node_identifier", base, issues)
                        report(mapping.toNode != null, "to_node", "to_node_identifier", base, issues)
                    }
                    else -> {}
                }
            }
        }
    }

    private fun report(set: Boolean, field: String, replacement: String, base: Array<Any>, issues: MutableList<Issue>) {
        if (!set) return
        issues.add(
            Issue(
                code = "deprecated_mapping_field",
                message = "The mapping field '$field' is deprecated and ignored, use '$replacement' instead",
                path = jsonPointerOf(*base, field),
                details = mapOf("field" to field, "replacement" to replacement)
            )
        )
    }
}
