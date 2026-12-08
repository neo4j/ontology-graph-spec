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
package org.neo4j.spec.graph.validate.relationship;

import java.util.List;
import java.util.stream.Collectors;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.source.Table;
import org.neo4j.spec.graph.model.property.Neo4jType;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.node.LocatedNodeMappings;

/**
 * The relationship column of a node identifier holds values the node's property can be set to.
 */
public final class RelationshipEndpointColumnType implements RelationshipValidation {
    public static final RelationshipEndpointColumnType INSTANCE = new RelationshipEndpointColumnType();

    private RelationshipEndpointColumnType() {}

    @Override
    public void validateRelationship(
            GraphModel model, String relationshipId, Relationship relationship, List<Issue> issues) {
        for (var located : LocatedRelationshipMappings.findRelationshipMappings(model, relationshipId)) {
            var mapping = located.getMapping();
            var table = model.getExtensions().getDataSourceTables().get(mapping.getTable());
            if (table == null) {
                continue;
            }
            var base = Issue.jsonPointerOf(
                    "extensions", "data_source_mappings", located.getMappingId(), located.getIndex());
            validateEndpoint(
                    model,
                    relationship.getFrom().getNode(),
                    mapping.getTable(),
                    table,
                    mapping.getFromNodeIdentifier(),
                    base + Issue.jsonPointerOf("from_node_identifier"),
                    issues);
            validateEndpoint(
                    model,
                    relationship.getTo().getNode(),
                    mapping.getTable(),
                    table,
                    mapping.getToNodeIdentifier(),
                    base + Issue.jsonPointerOf("to_node_identifier"),
                    issues);
        }
    }

    private static void validateEndpoint(
            GraphModel model,
            String nodeId,
            String tableId,
            Table table,
            List<IdentifierMapping> identifiers,
            String endPath,
            List<Issue> issues) {
        var node = model.getNodes().get(nodeId);
        if (node == null) {
            return;
        }
        for (int identifierIndex = 0; identifierIndex < identifiers.size(); identifierIndex++) {
            var identifier = identifiers.get(identifierIndex);
            String propertyId = identifier.getNodeProperty();
            if (propertyId == null) {
                continue;
            }
            var property = node.getProperties().get(propertyId);
            if (property == null || property.getType() == Neo4jType.ANY) {
                continue;
            }
            var column = table.getColumns().stream()
                    .filter(it -> it.getName().equals(identifier.getRelationshipColumn()))
                    .findFirst()
                    .orElse(null);
            if (column == null || column.getSupported().isEmpty()) {
                continue;
            }
            boolean cloudSourced = LocatedNodeMappings.findNodeMappings(model, nodeId).stream()
                    .filter(it -> it.getMapping().getProperties().containsKey(propertyId))
                    .anyMatch(nodeMapping -> {
                        var nodeTable = model.getExtensions()
                                .getDataSourceTables()
                                .get(nodeMapping.getMapping().getTable());
                        if (nodeTable == null) {
                            return false;
                        }
                        String nodeColumn = nodeMapping
                                .getMapping()
                                .getProperties()
                                .get(propertyId)
                                .getColumn();
                        return nodeTable.getColumns().stream()
                                .anyMatch(it -> it.getName().equals(nodeColumn)
                                        && !it.getSupported().isEmpty());
                    });
            if (!cloudSourced || column.getSupported().contains(property.getType())) {
                continue;
            }
            String supported = column.getSupported().stream()
                    .map(type -> Neo4jType.toString(type))
                    .collect(Collectors.joining(", "));
            issues.add(new Issue(
                    "incompatible_relationship_endpoint_column_type",
                    "The field '" + column.getName() + "' (raw type: " + column.getType()
                            + ", supported Neo4j type(s): " + supported + ") of table '" + tableId
                            + "' cannot be converted to the '" + propertyId + "' ("
                            + Neo4jType.toString(property.getType())
                            + ") property on the '" + node.getLabels().getIdentifier() + "' node.",
                    endPath + Issue.jsonPointerOf(identifierIndex, "relationship_column")));
        }
    }
}
