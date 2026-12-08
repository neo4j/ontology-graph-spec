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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.QueryMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.node.LocatedNodeMappings;

/**
 * Both ends of a relationship mapping say how to find their node, covering a key of that node.
 */
public final class RelationshipEndpointMapping implements RelationshipValidation {
    public static final RelationshipEndpointMapping INSTANCE = new RelationshipEndpointMapping();

    private RelationshipEndpointMapping() {}

    @Override
    public void validateRelationship(
            GraphModel model, String relationshipId, Relationship relationship, List<Issue> issues) {
        if (!hasStructuredDataSource(model)) {
            return;
        }
        var mappings = LocatedRelationshipMappings.findRelationshipMappings(model, relationshipId);
        if (mappings.isEmpty()) {
            var path = Issue.jsonPointerOf("relationships", relationshipId);
            issues.add(missingEndpoint(relationshipId, "source", path));
            issues.add(missingEndpoint(relationshipId, "target", path));
            return;
        }
        for (var located : mappings) {
            var mapping = located.getMapping();
            var base = Issue.jsonPointerOf(
                    "extensions", "data_source_mappings", located.getMappingId(), located.getIndex());
            validateEndpoint(
                    model,
                    relationshipId,
                    relationship.getFrom().getNode(),
                    "source",
                    mapping.getFromNodeIdentifier(),
                    base + Issue.jsonPointerOf("from_node_identifier"),
                    issues);
            validateEndpoint(
                    model,
                    relationshipId,
                    relationship.getTo().getNode(),
                    "target",
                    mapping.getToNodeIdentifier(),
                    base + Issue.jsonPointerOf("to_node_identifier"),
                    issues);
        }
    }

    private static void validateEndpoint(
            GraphModel model,
            String relationshipId,
            String nodeId,
            String end,
            List<IdentifierMapping> identifiers,
            String path,
            List<Issue> issues) {
        String code = "missing_relationship_" + end + "_mapping";
        if (identifiers.isEmpty()) {
            issues.add(missingEndpoint(relationshipId, end, path));
            return;
        }
        Set<String> properties = identifiers.stream()
                .map(IdentifierMapping::getNodeProperty)
                .filter(it -> it != null)
                .collect(Collectors.toCollection(HashSet::new));
        Set<String> columns = identifiers.stream()
                .map(IdentifierMapping::getNodeColumn)
                .filter(it -> it != null)
                .collect(Collectors.toCollection(HashSet::new));
        boolean identifying = false;
        boolean covered = false;
        for (var located : LocatedNodeMappings.findNodeMappings(model, nodeId)) {
            NodeMapping nodeMapping = located.getMapping();
            if (!nodeMapping.getIdentifyingProperties().isEmpty()) {
                identifying = true;
                covered |= properties.containsAll(nodeMapping.getIdentifyingProperties());
            }
            if (!nodeMapping.getIdentifyingColumns().isEmpty()) {
                identifying = true;
                covered |= columns.containsAll(nodeMapping.getIdentifyingColumns());
            }
        }
        if (identifying && !covered) {
            issues.add(new Issue(
                    code,
                    "Relationship '" + relationshipId + "' " + end + " mapping does not cover a key of node '" + nodeId
                            + "'",
                    path));
        }
    }

    private static Issue missingEndpoint(String relationshipId, String end, String path) {
        return new Issue(
                "missing_relationship_" + end + "_mapping",
                "Relationship '" + relationshipId + "' mapping has no " + end + " node mapping",
                path);
    }

    private static boolean hasStructuredDataSource(GraphModel model) {
        boolean hasQuery = false;
        for (List<Mapping> mappings :
                model.getExtensions().getDataSourceMappings().values()) {
            for (Mapping mapping : mappings) {
                if (mapping instanceof NodeMapping || mapping instanceof RelationshipMapping) {
                    return true;
                }
                if (mapping instanceof QueryMapping) {
                    hasQuery = true;
                }
            }
        }
        return !hasQuery && !model.getExtensions().getDataSourceTables().isEmpty();
    }
}
