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
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * Each identifier matching the end node of a relationship mapping sets exactly one of `node_property` and
 * `node_column`, and a `node_property` is a property of that end node.
 */
public final class MappingNodeIdentifier implements Validation {
    public static final MappingNodeIdentifier INSTANCE = new MappingNodeIdentifier();

    private MappingNodeIdentifier() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var listId = entry.getKey();
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                if (!(mappings.get(index) instanceof RelationshipMapping)) {
                    continue;
                }
                var mapping = (RelationshipMapping) mappings.get(index);
                var relationship = model.getRelationships().get(mapping.getRelationship());
                String fromNode = relationship == null || relationship.getFrom() == null
                        ? null
                        : relationship.getFrom().getNode();
                String toNode = relationship == null || relationship.getTo() == null
                        ? null
                        : relationship.getTo().getNode();
                validateEnd(
                        model,
                        listId,
                        index,
                        mapping,
                        "from_node_identifier",
                        mapping.getFromNodeIdentifier(),
                        fromNode,
                        issues);
                validateEnd(
                        model,
                        listId,
                        index,
                        mapping,
                        "to_node_identifier",
                        mapping.getToNodeIdentifier(),
                        toNode,
                        issues);
            }
        }
    }

    private void validateEnd(
            GraphModel model,
            String listId,
            int index,
            RelationshipMapping mapping,
            String field,
            List<IdentifierMapping> identifiers,
            String nodeId,
            List<Issue> issues) {
        for (int i = 0; i < identifiers.size(); i++) {
            var identifier = identifiers.get(i);
            String path = Issue.jsonPointerOf("extensions", "data_source_mappings", listId, index, field, i);
            if ((identifier.getNodeProperty() == null) == (identifier.getNodeColumn() == null)) {
                issues.add(new Issue(
                        "invalid_mapping_node_identifier",
                        "A node identifier of a '" + mapping.getRelationship()
                                + "' mapping must set exactly one of node_property and node_column",
                        path,
                        Map.of("relationship", mapping.getRelationship())));
                continue;
            }
            String propertyId = identifier.getNodeProperty();
            if (propertyId == null || nodeId == null) {
                continue;
            }
            var node = model.getNodes().get(nodeId);
            if (node == null) {
                continue;
            }
            if (!node.getProperties().containsKey(propertyId)) {
                issues.add(new Issue(
                        "unknown_mapping_node_identifier_property",
                        "Node identifier property '" + propertyId + "' is not a property of node '" + nodeId + "'",
                        Issue.jsonPointerOf(
                                "extensions", "data_source_mappings", listId, index, field, i, "node_property"),
                        Map.of("node", nodeId, "property", propertyId)));
            }
        }
    }
}
