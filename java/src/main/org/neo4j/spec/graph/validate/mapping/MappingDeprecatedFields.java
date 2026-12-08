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

import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * The {@code key} of node and relationship mappings and the {@code from_node} and {@code to_node} of relationship
 * mappings are deprecated and only read from documents of older versions, which are migrated to
 * {@code identifying_properties}, {@code from_node_identifier} and {@code to_node_identifier}. A field still set after
 * migration is ignored by every other check, so it is reported with the field which replaces it.
 */
@SuppressWarnings("deprecation")
public final class MappingDeprecatedFields implements Validation {
    public static final MappingDeprecatedFields INSTANCE = new MappingDeprecatedFields();

    private MappingDeprecatedFields() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                var mapping = mappings.get(index);
                Object[] base = {"extensions", "data_source_mappings", entry.getKey(), index};
                if (mapping instanceof NodeMapping) {
                    var node = (NodeMapping) mapping;
                    report(!node.getKey().isEmpty(), "key", "identifying_properties", base, issues);
                } else if (mapping instanceof RelationshipMapping) {
                    var relationship = (RelationshipMapping) mapping;
                    report(!relationship.getKey().isEmpty(), "key", "identifying_properties", base, issues);
                    report(relationship.getFromNode() != null, "from_node", "from_node_identifier", base, issues);
                    report(relationship.getToNode() != null, "to_node", "to_node_identifier", base, issues);
                }
            }
        }
    }

    private static void report(boolean set, String field, String replacement, Object[] base, List<Issue> issues) {
        if (!set) {
            return;
        }
        Object[] path = new Object[base.length + 1];
        System.arraycopy(base, 0, path, 0, base.length);
        path[base.length] = field;
        issues.add(new Issue(
                "deprecated_mapping_field",
                "The mapping field '" + field + "' is deprecated and ignored, use '" + replacement + "' instead",
                Issue.jsonPointerOf(path),
                Map.of("field", field, "replacement", replacement)));
    }
}
