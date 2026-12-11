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
package org.neo4j.spec.graph.validate.node;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.GraphModelExtensions;
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.property.Property;
import org.neo4j.spec.graph.validate.Issue;

class NodeMappingKeyTest {
    private static GraphModel model(NodeMapping mapping) {
        return GraphModel.builder("1", "test")
                .nodes(Map.of(
                        "person",
                        Node.builder()
                                .properties(Map.of(
                                        "name", Property.builder().build(),
                                        "a", Property.builder().build(),
                                        "b", Property.builder().build(),
                                        "id", Property.builder().build()))
                                .build()))
                .relationships(Map.of())
                .extensions(GraphModelExtensions.builder()
                        .dataSourceMappings(Map.of("m", List.<Mapping>of(mapping)))
                        .build())
                .build();
    }

    private static List<Issue> validate(NodeMapping mapping, NodeValidation validation) {
        List<Issue> issues = new ArrayList<>();
        validation.validate(model(mapping), issues);
        return issues;
    }

    private static NodeMapping.Builder mapping() {
        return NodeMapping.builder("person", "people.csv", Map.of());
    }

    @Test
    void failWhenNoIdentifierIsDefined() {
        var issues = validate(mapping().build(), NodeMappingKey.INSTANCE);

        assertEquals(1, issues.size());
        assertEquals("missing_node_mapping_key", issues.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/m/0/identifying_properties",
                issues.get(0).getPath());
    }

    @Test
    void passWhenMappingHasIdentifyingProperties() {
        var mapping = mapping().identifyingProperties(List.of("name")).build();

        assertTrue(validate(mapping, NodeMappingKey.INSTANCE).isEmpty());
    }

    @Test
    void passWhenMappingHasIdentifyingColumns() {
        var mapping = mapping().identifyingColumns(List.of("id")).build();

        assertTrue(validate(mapping, NodeMappingKey.INSTANCE).isEmpty());
    }

    @Test
    void failWhenMappingKeyIsNotAPropertyOfTheNode() {
        var mapping =
                mapping().identifyingProperties(List.of("name", "missing")).build();
        var issues = validate(mapping, NodeMappingKey.INSTANCE);

        assertEquals(1, issues.size());
        assertEquals("invalid_node_mapping_key", issues.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/m/0/identifying_properties/1",
                issues.get(0).getPath());
        assertEquals(
                Map.of("node", "person", "property", "missing"), issues.get(0).getDetails());
    }

    @Test
    void failOnRepeatedIdentifyingProperty() {
        var mapping = mapping().identifyingProperties(List.of("a", "b", "a")).build();
        var issues = validate(mapping, NodeMappingKeyDuplicate.INSTANCE);

        assertEquals(1, issues.size());
        assertEquals("duplicate_node_mapping_key", issues.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/m/0/identifying_properties/2",
                issues.get(0).getPath());
    }

    @Test
    void failOnRepeatedIdentifyingColumn() {
        var mapping = mapping().identifyingColumns(List.of("a", "a")).build();
        var issues = validate(mapping, NodeMappingKeyDuplicate.INSTANCE);

        assertEquals(1, issues.size());
        assertEquals("duplicate_node_mapping_key", issues.get(0).getCode());
        assertEquals(
                "/extensions/data_source_mappings/m/0/identifying_columns/1",
                issues.get(0).getPath());
    }
}
