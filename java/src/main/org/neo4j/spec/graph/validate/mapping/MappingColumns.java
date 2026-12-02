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
import org.neo4j.spec.graph.model.extension.mapping.PropertyMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.model.extension.source.Table;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * Every property mapping of a node or relationship mapping, including those of a relationship mapping's
 * {@code from_node} and {@code to_node}, must name a column of the mapping's table.
 */
public final class MappingColumns implements Validation {
    public static final MappingColumns INSTANCE = new MappingColumns();

    private MappingColumns() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var listId = entry.getKey();
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                String path = Issue.jsonPointerOf("extensions", "data_source_mappings", listId, index);
                if (mappings.get(index) instanceof NodeMapping mapping) {
                    Table table = model.getExtensions().getDataSourceTables().get(mapping.getTable());
                    if (table == null) {
                        continue;
                    }
                    validateColumns(
                            mapping.getTable(),
                            table,
                            mapping.getProperties(),
                            path + Issue.jsonPointerOf("properties"),
                            "missing_node_mapping_column",
                            issues);
                } else if (mappings.get(index) instanceof RelationshipMapping mapping) {
                    Table table = model.getExtensions().getDataSourceTables().get(mapping.getTable());
                    if (table == null) {
                        continue;
                    }
                    validateColumns(
                            mapping.getTable(),
                            table,
                            mapping.getProperties(),
                            path + Issue.jsonPointerOf("properties"),
                            "missing_relationship_mapping_column",
                            issues);
                    validateColumns(
                            mapping.getTable(),
                            table,
                            mapping.getFromNode().getProperties(),
                            path + Issue.jsonPointerOf("from_node", "properties"),
                            "missing_relationship_mapping_column",
                            issues);
                    validateColumns(
                            mapping.getTable(),
                            table,
                            mapping.getToNode().getProperties(),
                            path + Issue.jsonPointerOf("to_node", "properties"),
                            "missing_relationship_mapping_column",
                            issues);
                }
            }
        }
    }

    private static void validateColumns(
            String tableId,
            Table table,
            Map<String, PropertyMapping> properties,
            String path,
            String code,
            List<Issue> issues) {
        for (var entry : properties.entrySet()) {
            var propertyId = entry.getKey();
            var column = entry.getValue().getColumn();
            if (table.getColumns().stream()
                    .noneMatch(tableColumn -> tableColumn.getName().equals(column))) {
                issues.add(new Issue(
                        code,
                        "Missing column '" + column + "' for property '" + propertyId + "' in table '" + tableId + "'",
                        path + Issue.jsonPointerOf(propertyId, "column")));
            }
        }
    }
}
