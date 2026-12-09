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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.GraphModelExtensions;
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.model.relationship.RelationshipTarget;
import org.neo4j.spec.graph.validate.Issue;

class MappingIdentifyingConsistencyTest {
    private static List<Issue> issues(List<Mapping> load, List<Mapping> other) {
        var target = RelationshipTarget.builder().node("a").build();
        var sets = new LinkedHashMap<String, List<Mapping>>();
        sets.put("load", load);
        if (!other.isEmpty()) sets.put("other", other);
        var model = GraphModel.builder("1", "t")
                .nodes(Map.of("a", Node.builder().build()))
                .relationships(
                        Map.of("r", Relationship.builder("R", target, target).build()))
                .extensions(
                        GraphModelExtensions.builder().dataSourceMappings(sets).build())
                .build();
        List<Issue> issues = new ArrayList<>();
        MappingIdentifyingConsistency.INSTANCE.validate(model, issues);
        return issues;
    }

    private static NodeMapping node(String table) {
        return NodeMapping.builder("a", table, Map.of()).build();
    }

    @Test
    void passWhenMappingsOfAnEntityShareIdentifyingFieldsInAnyOrder() {
        var one = NodeMapping.builder("a", "t1", Map.of())
                .identifyingProperties(List.of("x", "y"))
                .build();
        var two = NodeMapping.builder("a", "t2", Map.of())
                .identifyingProperties(List.of("y", "x"))
                .build();

        assertTrue(
                issues(List.of(one, two, RelationshipMapping.builder("r", "t3").build()), List.of())
                        .isEmpty());
    }

    @Test
    void reportNodeMappingsWithDifferentIdentifyingFieldsThanTheFirst() {
        var first = NodeMapping.builder("a", "t1", Map.of())
                .identifyingColumns(List.of("id"))
                .build();
        var columns = NodeMapping.builder("a", "t2", Map.of())
                .identifyingColumns(List.of("ssn"))
                .build();
        var properties = NodeMapping.builder("a", "t3", Map.of())
                .identifyingProperties(List.of("id"))
                .build();

        var issues = issues(List.of(first, columns), List.of(properties));

        assertEquals(
                List.of(
                        "/extensions/data_source_mappings/load/1/identifying_columns",
                        "/extensions/data_source_mappings/other/0/identifying_properties",
                        "/extensions/data_source_mappings/other/0/identifying_columns"),
                issues.stream().map(Issue::getPath).collect(Collectors.toList()));
        assertEquals(
                Set.of("inconsistent_node_mapping_key"),
                issues.stream().map(Issue::getCode).collect(Collectors.toSet()));
        assertEquals(Map.of("node", "a"), issues.get(0).getDetails());
    }

    @Test
    void skipNodeMappingsWithoutIdentifyingFields() {
        var first = NodeMapping.builder("a", "t1", Map.of())
                .identifyingColumns(List.of("id"))
                .build();

        assertTrue(issues(List.of(first, node("t2")), List.of()).isEmpty());
    }

    @Test
    void reportRelationshipMappingsWithDifferentIdentifyingFieldsThanTheFirst() {
        var first = RelationshipMapping.builder("r", "t1")
                .identifyingProperties(List.of("w"))
                .build();
        var second = RelationshipMapping.builder("r", "t2").build();

        var issues = issues(List.of(first, second), List.of());

        assertEquals(1, issues.size());
        assertEquals(
                "/extensions/data_source_mappings/load/1/identifying_properties",
                issues.get(0).getPath());
        assertEquals("inconsistent_relationship_mapping_key", issues.get(0).getCode());
        assertEquals(Map.of("relationship", "r"), issues.get(0).getDetails());
    }
}
