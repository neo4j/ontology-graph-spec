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
package org.neo4j.spec.graph.validate.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * Relationship mappings match nodes by the identifying properties or columns of the node, so every mapping of a node
 * must use the same ones, whichever table backs it. Likewise every mapping of a relationship. The first mapping, in
 * mapping set then list order, fixes them and each later mapping with different {@code identifying_properties} or
 * {@code identifying_columns} is reported, ignoring order. Node mappings without any are skipped, they are reported by
 * {@code missing_node_mapping_key}.
 */
public final class MappingIdentifyingConsistency implements Validation {
    public static final MappingIdentifyingConsistency INSTANCE = new MappingIdentifyingConsistency();

    private MappingIdentifyingConsistency() {}

    private static final class Identifying {
        final Set<String> properties;
        final Set<String> columns;
        final Object[] base;

        Identifying(List<String> properties, List<String> columns, Object[] base) {
            this.properties = new LinkedHashSet<>(properties);
            this.columns = new LinkedHashSet<>(columns);
            this.base = base;
        }
    }

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        Map<String, List<Identifying>> nodes = new LinkedHashMap<>();
        Map<String, List<Identifying>> relationships = new LinkedHashMap<>();
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                var mapping = mappings.get(index);
                Object[] base = {"extensions", "data_source_mappings", entry.getKey(), index};
                if (mapping instanceof NodeMapping) {
                    var node = (NodeMapping) mapping;
                    var identifying =
                            new Identifying(node.getIdentifyingProperties(), node.getIdentifyingColumns(), base);
                    if (!identifying.properties.isEmpty() || !identifying.columns.isEmpty()) {
                        nodes.computeIfAbsent(node.getNode(), k -> new ArrayList<>())
                                .add(identifying);
                    }
                } else if (mapping instanceof RelationshipMapping) {
                    var relationship = (RelationshipMapping) mapping;
                    relationships
                            .computeIfAbsent(relationship.getRelationship(), k -> new ArrayList<>())
                            .add(new Identifying(
                                    relationship.getIdentifyingProperties(),
                                    relationship.getIdentifyingColumns(),
                                    base));
                }
            }
        }
        nodes.forEach((id, found) -> report("inconsistent_node_mapping_key", "node", id, found, issues));
        relationships.forEach(
                (id, found) -> report("inconsistent_relationship_mapping_key", "relationship", id, found, issues));
    }

    private static void report(String code, String kind, String id, List<Identifying> found, List<Issue> issues) {
        var first = found.get(0);
        for (var other : found.subList(1, found.size())) {
            if (!other.properties.equals(first.properties)) {
                issues.add(issue(code, kind, id, other, "identifying_properties"));
            }
            if (!other.columns.equals(first.columns)) {
                issues.add(issue(code, kind, id, other, "identifying_columns"));
            }
        }
    }

    private static Issue issue(String code, String kind, String id, Identifying other, String field) {
        Object[] path = new Object[other.base.length + 1];
        System.arraycopy(other.base, 0, path, 0, other.base.length);
        path[other.base.length] = field;
        return new Issue(
                code,
                "Every mapping of " + kind + " '" + id + "' must have the same " + field + " as its first mapping",
                Issue.jsonPointerOf(path),
                Map.of(kind, id));
    }
}
