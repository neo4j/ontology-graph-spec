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
package org.neo4j.spec.graph.validate

import org.neo4j.spec.graph.model.GraphModel

/**
 * Index and constraint names must be unique across the whole model, as Neo4j keeps a single namespace for every index
 * and constraint in a database, on nodes and relationships alike. Any name used by more than one index or constraint
 * is a `duplicate_index_or_constraint_name`, attached to every index and constraint carrying that name. Names are
 * compared exactly, and blank and missing names are skipped.
 */
object IndexOrConstraintNameConflict : Validation {
    private class Named(val name: String, val description: String, val path: String)

    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        val named = mutableListOf<Named>()
        fun add(name: String?, description: String, vararg path: Any) {
            if (!name.isNullOrBlank()) {
                named.add(Named(name, description, jsonPointerOf(*path, "name")))
            }
        }

        for ((nodeId, node) in model.nodes) {
            for ((indexId, index) in node.extensions.indexes) {
                add(
                    index.name,
                    "Index '$indexId' on node '$nodeId'",
                    "nodes",
                    nodeId,
                    "extensions",
                    "indexes",
                    indexId
                )
            }
            for ((constraintId, constraint) in node.constraints) {
                add(
                    constraint.name,
                    "Constraint '$constraintId' on node '$nodeId'",
                    "nodes",
                    nodeId,
                    "constraints",
                    constraintId
                )
            }
        }
        for ((relationshipId, relationship) in model.relationships) {
            for ((indexId, index) in relationship.extensions.indexes) {
                add(
                    index.name,
                    "Index '$indexId' on relationship '$relationshipId'",
                    "relationships",
                    relationshipId,
                    "extensions",
                    "indexes",
                    indexId
                )
            }
            for ((constraintId, constraint) in relationship.constraints) {
                add(
                    constraint.name,
                    "Constraint '$constraintId' on relationship '$relationshipId'",
                    "relationships",
                    relationshipId,
                    "constraints",
                    constraintId
                )
            }
        }

        val counts = named.groupingBy { it.name }.eachCount()
        for (entry in named) {
            if (counts.getValue(entry.name) > 1) {
                issues.add(
                    Issue(
                        code = "duplicate_index_or_constraint_name",
                        message = "${entry.description} reuses name '${entry.name}' " +
                            "already used by another index or constraint",
                        path = entry.path
                    )
                )
            }
        }
    }
}
