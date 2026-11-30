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
package org.neo4j.spec.graph.validate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;

/**
 * Index and constraint names must be unique across the whole model, as Neo4j keeps a single namespace for every index
 * and constraint in a database, on nodes and relationships alike. Any name used by more than one index or constraint
 * is a {@code duplicate_index_or_constraint_name}, attached to every index and constraint carrying that name. Names are
 * compared exactly, and blank and missing names are skipped.
 */
public final class IndexOrConstraintNameConflict implements Validation {
    public static final IndexOrConstraintNameConflict INSTANCE = new IndexOrConstraintNameConflict();

    private IndexOrConstraintNameConflict() {}

    private record Named(String name, String description, String path) {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        List<Named> named = new ArrayList<>();
        for (var node : model.getNodes().entrySet()) {
            String nodeId = node.getKey();
            for (var index : node.getValue().getExtensions().getIndexes().entrySet()) {
                add(
                        named,
                        index.getValue().getName(),
                        "Index '" + index.getKey() + "' on node '" + nodeId + "'",
                        Issue.jsonPointerOf("nodes", nodeId, "extensions", "indexes", index.getKey(), "name"));
            }
            for (var constraint : node.getValue().getConstraints().entrySet()) {
                add(
                        named,
                        constraint.getValue().getName(),
                        "Constraint '" + constraint.getKey() + "' on node '" + nodeId + "'",
                        Issue.jsonPointerOf("nodes", nodeId, "constraints", constraint.getKey(), "name"));
            }
        }
        for (var relationship : model.getRelationships().entrySet()) {
            String relationshipId = relationship.getKey();
            for (var index :
                    relationship.getValue().getExtensions().getIndexes().entrySet()) {
                add(
                        named,
                        index.getValue().getName(),
                        "Index '" + index.getKey() + "' on relationship '" + relationshipId + "'",
                        Issue.jsonPointerOf(
                                "relationships", relationshipId, "extensions", "indexes", index.getKey(), "name"));
            }
            for (var constraint : relationship.getValue().getConstraints().entrySet()) {
                add(
                        named,
                        constraint.getValue().getName(),
                        "Constraint '" + constraint.getKey() + "' on relationship '" + relationshipId + "'",
                        Issue.jsonPointerOf(
                                "relationships", relationshipId, "constraints", constraint.getKey(), "name"));
            }
        }

        Map<String, Integer> counts = new HashMap<>();
        for (Named entry : named) {
            counts.merge(entry.name(), 1, Integer::sum);
        }
        for (Named entry : named) {
            if (counts.get(entry.name()) > 1) {
                issues.add(new Issue(
                        "duplicate_index_or_constraint_name",
                        entry.description() + " reuses name '" + entry.name() + "' "
                                + "already used by another index or constraint",
                        entry.path()));
            }
        }
    }

    private static void add(List<Named> named, String name, String description, String path) {
        if (name != null && !name.isBlank()) {
            named.add(new Named(name, description, path));
        }
    }
}
