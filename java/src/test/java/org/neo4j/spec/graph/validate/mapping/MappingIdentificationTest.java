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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.GraphModelExtensions;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.model.relationship.RelationshipTarget;
import org.neo4j.spec.graph.validate.Issue;

class MappingIdentificationTest {
    private static List<Issue> issues(Mapping... mappings) {
        var target = RelationshipTarget.builder().node("a").build();
        var model = GraphModel.builder("1", "t")
                .nodes(Map.of("a", Node.builder().build()))
                .relationships(
                        Map.of("r", Relationship.builder("R", target, target).build()))
                .extensions(GraphModelExtensions.builder()
                        .dataSourceMappings(Map.of("load", List.of(mappings)))
                        .build())
                .build();
        List<Issue> issues = new ArrayList<>();
        MappingIdentification.INSTANCE.validate(model, issues);
        return issues;
    }

    private static RelationshipMapping relationship() {
        return RelationshipMapping.builder("r", "t")
                .fromNodeIdentifier(
                        List.of(IdentifierMapping.builder("f").nodeColumn("id").build()))
                .build();
    }

    @Test
    void passWhenEveryMappingUsesOneStyle() {
        var node = NodeMapping.builder("a", "t", Map.of())
                .identifyingColumns(List.of("id"))
                .build();

        assertTrue(issues(node, relationship()).isEmpty());
    }

    @Test
    void reportFieldsOfTheOtherStyleThanTheFirst() {
        var node = NodeMapping.builder("a", "t", Map.of())
                .identifyingProperties(List.of("id"))
                .identifyingColumns(List.of("id"))
                .build();

        var issues = issues(node, relationship());

        assertEquals(
                List.of(
                        "/extensions/data_source_mappings/load/0/identifying_columns",
                        "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column"),
                issues.stream().map(Issue::getPath).collect(Collectors.toList()));
        assertEquals(
                Set.of("mixed_mapping_identification"),
                issues.stream().map(Issue::getCode).collect(Collectors.toSet()));
        assertEquals(Map.of("style", "properties"), issues.get(0).getDetails());
    }
}
