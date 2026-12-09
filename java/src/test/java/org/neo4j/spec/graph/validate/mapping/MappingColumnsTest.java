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
import org.neo4j.spec.graph.model.extension.source.Table;
import org.neo4j.spec.graph.model.extension.source.TableColumn;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.model.relationship.Relationship;
import org.neo4j.spec.graph.model.relationship.RelationshipTarget;
import org.neo4j.spec.graph.validate.Issue;

class MappingColumnsTest {
    private static Table table(String... columns) {
        var list = new ArrayList<TableColumn>();
        for (var name : columns) {
            list.add(TableColumn.builder().name(name).build());
        }
        return Table.builder("local").columns(list).build();
    }

    private static List<Issue> issues(Mapping... mappings) {
        var target = RelationshipTarget.builder().node("a").build();
        var model = GraphModel.builder("1", "t")
                .nodes(Map.of("a", Node.builder().build()))
                .relationships(
                        Map.of("r", Relationship.builder("R", target, target).build()))
                .extensions(GraphModelExtensions.builder()
                        .dataSourceTables(Map.of("nodes", table("id"), "rels", table("from_id", "to_id")))
                        .dataSourceMappings(Map.of("load", List.of(mappings)))
                        .build())
                .build();
        List<Issue> issues = new ArrayList<>();
        MappingColumns.INSTANCE.validate(model, issues);
        return issues;
    }

    private static NodeMapping node() {
        return NodeMapping.builder("a", "nodes", Map.of())
                .identifyingColumns(List.of("id"))
                .build();
    }

    @Test
    void passWhenEveryColumnIsInItsTable() {
        var relationship = RelationshipMapping.builder("r", "rels")
                .fromNodeIdentifier(List.of(
                        IdentifierMapping.builder("from_id").nodeColumn("id").build()))
                .build();

        assertTrue(issues(node(), relationship).isEmpty());
    }

    @Test
    void failOnUnknownIdentifyingRelationshipAndNodeColumns() {
        var relationship = RelationshipMapping.builder("r", "rels")
                .identifyingColumns(List.of("x"))
                .fromNodeIdentifier(
                        List.of(IdentifierMapping.builder("z").nodeColumn("y").build()))
                .build();

        var issues = issues(node(), relationship);

        assertEquals(
                Set.of(
                        "/extensions/data_source_mappings/load/1/identifying_columns/0|"
                                + Map.of("table", "rels", "column", "x"),
                        "/extensions/data_source_mappings/load/1/from_node_identifier/0/relationship_column|"
                                + Map.of("table", "rels", "column", "z"),
                        "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column|"
                                + Map.of("table", "nodes", "column", "y")),
                issues.stream().map(it -> it.getPath() + "|" + it.getDetails()).collect(Collectors.toSet()));
        assertEquals(
                Set.of("unknown_mapping_column"),
                issues.stream().map(Issue::getCode).collect(Collectors.toSet()));
    }

    @Test
    void skipTablesWhichAreNotDeclared() {
        var mapping = NodeMapping.builder("a", "other", Map.of())
                .identifyingColumns(List.of("q"))
                .build();

        assertTrue(issues(mapping).isEmpty());
    }
}
