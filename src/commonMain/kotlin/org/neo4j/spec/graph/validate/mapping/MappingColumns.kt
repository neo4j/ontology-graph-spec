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
import org.neo4j.spec.graph.model.extension.mapping.PropertyMapping
import org.neo4j.spec.graph.model.extension.mapping.QueryMapping
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import org.neo4j.spec.graph.model.extension.source.Table
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * Every property mapping of a node or relationship mapping, including those of a relationship mapping's `from_node`
 * and `to_node`, must name a column of the mapping's table.
 */
object MappingColumns : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                val path = jsonPointerOf("extensions", "data_source_mappings", listId, index)
                when (mapping) {
                    is NodeMapping -> {
                        val table = model.extensions.dataSourceTables[mapping.table] ?: continue
                        validateColumns(
                            mapping.table,
                            table,
                            mapping.properties,
                            "$path${jsonPointerOf("properties")}",
                            "missing_node_mapping_column",
                            issues
                        )
                    }
                    is RelationshipMapping -> {
                        val table = model.extensions.dataSourceTables[mapping.table] ?: continue
                        validateColumns(
                            mapping.table,
                            table,
                            mapping.properties,
                            "$path${jsonPointerOf("properties")}",
                            "missing_relationship_mapping_column",
                            issues
                        )
                        validateColumns(
                            mapping.table,
                            table,
                            mapping.fromNode.properties,
                            "$path${jsonPointerOf("from_node", "properties")}",
                            "missing_relationship_mapping_column",
                            issues
                        )
                        validateColumns(
                            mapping.table,
                            table,
                            mapping.toNode.properties,
                            "$path${jsonPointerOf("to_node", "properties")}",
                            "missing_relationship_mapping_column",
                            issues
                        )
                    }
                    is QueryMapping -> {}
                }
            }
        }
    }

    private fun validateColumns(
        tableId: String,
        table: Table,
        properties: Map<String, PropertyMapping>,
        path: String,
        code: String,
        issues: MutableList<Issue>
    ) {
        for ((propertyId, propertyMapping) in properties) {
            if (table.columns.none { it.name == propertyMapping.column }) {
                issues.add(
                    Issue(
                        code = code,
                        message = "Missing column '${propertyMapping.column}' for property '$propertyId' in table " +
                            "'$tableId'",
                        path = "$path${jsonPointerOf(propertyId, "column")}"
                    )
                )
            }
        }
    }
}
