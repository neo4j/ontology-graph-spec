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
 * The mappings of a model identify nodes and relationships either by properties or by columns, never both. The first
 * identifying field, in mapping set then list order, fixes the style, and every field of the other style is reported.
 */
object MappingIdentification : Validation {
    private const val PROPERTIES = "properties"
    private const val COLUMNS = "columns"

    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        var style: String? = null
        for ((fieldStyle, path) in fields(model)) {
            if (style == null) {
                style = fieldStyle
            } else if (fieldStyle != style) {
                issues.add(
                    Issue(
                        code = "mixed_mapping_identification",
                        message = "Mappings are identified by $style, so this one can't be identified by $fieldStyle",
                        path = jsonPointerOf(*path),
                        details = mapOf("style" to style)
                    )
                )
            }
        }
    }

    private fun fields(model: GraphModel): Sequence<Pair<String, Array<Any>>> = sequence {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                val base = arrayOf<Any>("extensions", "data_source_mappings", listId, index)
                val (properties, columns) = when (mapping) {
                    is NodeMapping -> mapping.identifyingProperties to mapping.identifyingColumns
                    is RelationshipMapping -> mapping.identifyingProperties to mapping.identifyingColumns
                    else -> continue
                }
                if (properties.isNotEmpty()) yield(PROPERTIES to arrayOf<Any>(*base, "identifying_properties"))
                if (columns.isNotEmpty()) yield(COLUMNS to arrayOf<Any>(*base, "identifying_columns"))
                if (mapping !is RelationshipMapping) continue
                for ((field, identifiers) in listOf(
                    "from_node_identifier" to mapping.fromNodeIdentifier,
                    "to_node_identifier" to mapping.toNodeIdentifier
                )) {
                    for ((i, identifier) in identifiers.withIndex()) {
                        if (identifier.nodeProperty != null) {
                            yield(PROPERTIES to arrayOf<Any>(*base, field, i, "node_property"))
                        }
                        if (identifier.nodeColumn != null) {
                            yield(COLUMNS to arrayOf<Any>(*base, field, i, "node_column"))
                        }
                    }
                }
            }
        }
    }
}
