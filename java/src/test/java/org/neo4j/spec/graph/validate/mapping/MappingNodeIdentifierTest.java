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
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.GraphModelExtensions;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.property.Neo4jType;
import org.neo4j.spec.graph.model.property.Property;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.model.relationship.RelationshipTarget;
import org.neo4j.spec.graph.validate.Issue;

class MappingNodeIdentifierTest {
    private static List<Issue> issues(IdentifierMapping from) {
        var target = RelationshipTarget.builder().node("a").build();
        var to = IdentifierMapping.builder("to_id").nodeProperty("id").build();
        var mapping = RelationshipMapping.builder("r", "t")
                .fromNodeIdentifier(List.of(from))
                .toNodeIdentifier(List.of(to))
                .build();
        var model = GraphModel.builder("1", "t")
                .nodes(Map.of(
                        "a",
                        Node.builder()
                                .properties(Map.of(
                                        "id",
                                        Property.builder()
                                                .type(Neo4jType.STRING)
                                                .build()))
                                .build()))
                .relationships(
                        Map.of("r", Relationship.builder("R", target, target).build()))
                .extensions(GraphModelExtensions.builder()
                        .dataSourceMappings(Map.of("load", List.<Mapping>of(mapping)))
                        .build())
                .build();
        List<Issue> issues = new ArrayList<>();
        MappingNodeIdentifier.INSTANCE.validate(model, issues);
        return issues;
    }

    @Test
    void passForAPropertyOrAColumnIdentifier() {
        assertTrue(issues(IdentifierMapping.builder("from_id").nodeColumn("id").build())
                .isEmpty());
    }

    @Test
    void failWhenBothOrNeitherOfNodePropertyAndNodeColumnAreSet() {
        var both = issues(IdentifierMapping.builder("from_id")
                .nodeProperty("id")
                .nodeColumn("id")
                .build());
        assertEquals(1, both.size());
        assertEquals("invalid_mapping_node_identifier", both.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/load/0/from_node_identifier/0",
                both.get(0).getPath());
        var neither = issues(IdentifierMapping.builder("from_id").build());
        assertEquals(1, neither.size());
        assertEquals("invalid_mapping_node_identifier", neither.get(0).getCode());
    }

    @Test
    void failWhenTheNodePropertyIsUnknown() {
        var issues =
                issues(IdentifierMapping.builder("from_id").nodeProperty("nope").build());

        assertEquals(1, issues.size());
        assertEquals("unknown_mapping_node_identifier_property", issues.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/load/0/from_node_identifier/0/node_property",
                issues.get(0).getPath());
        assertEquals(Map.of("node", "a", "property", "nope"), issues.get(0).getDetails());
    }
}
