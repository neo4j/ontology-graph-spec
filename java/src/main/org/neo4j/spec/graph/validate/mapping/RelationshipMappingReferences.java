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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.extension.mapping.TargetMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * A relationship mapping must map a relationship and a table that exist, and its property mappings, including those
 * of its {@code from_node} and {@code to_node}, must refer to properties of the mapped relationship or node.
 */
public final class RelationshipMappingReferences implements Validation {
    public static final RelationshipMappingReferences INSTANCE = new RelationshipMappingReferences();

    private RelationshipMappingReferences() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var listId = entry.getKey();
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                if (!(mappings.get(index) instanceof RelationshipMapping mapping)) {
                    continue;
                }
                String path = Issue.jsonPointerOf("extensions", "data_source_mappings", listId, index);
                Relationship relationship = model.getRelationships().get(mapping.getRelationship());
                if (relationship == null) {
                    issues.add(new Issue(
                            "missing_relationship_mapping_relationship",
                            "Missing relationship with id '" + mapping.getRelationship() + "' for relationship mapping",
                            path + Issue.jsonPointerOf("relationship")));
                } else {
                    for (var propertyId : mapping.getProperties().keySet()) {
                        if (!relationship.getProperties().containsKey(propertyId)) {
                            Map<String, String> details = new LinkedHashMap<>();
                            details.put("relationship", mapping.getRelationship());
                            details.put("property", propertyId);
                            issues.add(new Issue(
                                    "invalid_relationship_mapping_property",
                                    "Mapping property '" + propertyId + "' is not a property of relationship '"
                                            + mapping.getRelationship() + "'",
                                    path + Issue.jsonPointerOf("properties", propertyId),
                                    details));
                        }
                    }
                    validateTarget(
                            model,
                            relationship.getFrom().getNode(),
                            mapping.getFromNode(),
                            path + Issue.jsonPointerOf("from_node", "properties"),
                            issues);
                    validateTarget(
                            model,
                            relationship.getTo().getNode(),
                            mapping.getToNode(),
                            path + Issue.jsonPointerOf("to_node", "properties"),
                            issues);
                }
                if (!model.getExtensions().getDataSourceTables().containsKey(mapping.getTable())) {
                    issues.add(new Issue(
                            "missing_relationship_mapping_table",
                            "Missing table with id '" + mapping.getTable() + "' for relationship mapping",
                            path + Issue.jsonPointerOf("table")));
                }
            }
        }
    }

    private static void validateTarget(
            GraphModel model, String nodeId, TargetMapping target, String path, List<Issue> issues) {
        Node node = model.getNodes().get(nodeId);
        if (node == null) {
            return;
        }
        for (var propertyId : target.getProperties().keySet()) {
            if (!node.getProperties().containsKey(propertyId)) {
                Map<String, String> details = new LinkedHashMap<>();
                details.put("node", nodeId);
                details.put("property", propertyId);
                issues.add(new Issue(
                        "invalid_relationship_mapping_property",
                        "Mapping property '" + propertyId + "' is not a property of node '" + nodeId + "'",
                        path + Issue.jsonPointerOf(propertyId),
                        details));
            }
        }
    }
}
