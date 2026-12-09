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
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * A relationship mapping must map a relationship and a table that exist, and its property mappings must refer to the
 * mapped relationship's properties.
 */
object RelationshipMappingReferences : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                if (mapping !is RelationshipMapping) {
                    continue
                }
                val path = jsonPointerOf("extensions", "data_source_mappings", listId, index)
                val relationship = model.relationships[mapping.relationship]
                if (relationship == null) {
                    issues.add(
                        Issue(
                            code = "missing_relationship_mapping_relationship",
                            message = "Missing relationship with id '${mapping.relationship}' for relationship mapping",
                            path = "$path${jsonPointerOf("relationship")}"
                        )
                    )
                } else {
                    for (propertyId in mapping.properties.keys) {
                        if (!relationship.properties.containsKey(propertyId)) {
                            issues.add(
                                Issue(
                                    code = "invalid_relationship_mapping_property",
                                    message = "Mapping property '$propertyId' is not a property of relationship " +
                                        "'${mapping.relationship}'",
                                    path = "$path${jsonPointerOf("properties", propertyId)}",
                                    details = mapOf("relationship" to mapping.relationship, "property" to propertyId)
                                )
                            )
                        }
                    }
                }
                if (!model.extensions.dataSourceTables.containsKey(mapping.table)) {
                    issues.add(
                        Issue(
                            code = "missing_relationship_mapping_table",
                            message = "Missing table with id '${mapping.table}' for relationship mapping",
                            path = "$path${jsonPointerOf("table")}"
                        )
                    )
                }
            }
        }
    }
}
