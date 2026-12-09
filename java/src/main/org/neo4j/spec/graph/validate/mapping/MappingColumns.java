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
import org.neo4j.spec.graph.model.extension.mapping.Mapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * Columns a mapping identifies rows by are columns of the table they are read from: the `identifying_columns` and
 * the `relationship_column` of node identifiers are in the mapping's table, and a `node_column` is in the table of
 * each mapping of the end node in the same list. Tables which aren't declared in `data_source_tables` are skipped.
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
                var mapping = mappings.get(index);
                Object[] base = {"extensions", "data_source_mappings", listId, index};
                if (mapping instanceof NodeMapping) {
                    var nodeMapping = (NodeMapping) mapping;
                    identifyingColumns(
                            model, nodeMapping.getTable(), nodeMapping.getIdentifyingColumns(), base, issues);
                } else if (mapping instanceof RelationshipMapping) {
                    validateRelationship(model, mappings, (RelationshipMapping) mapping, base, issues);
                }
            }
        }
    }

    private void identifyingColumns(
            GraphModel model, String table, List<String> columns, Object[] base, List<Issue> issues) {
        for (int i = 0; i < columns.size(); i++) {
            check(model, table, columns.get(i), path(base, "identifying_columns", i), issues);
        }
    }

    private void validateRelationship(
            GraphModel model, List<Mapping> mappings, RelationshipMapping mapping, Object[] base, List<Issue> issues) {
        identifyingColumns(model, mapping.getTable(), mapping.getIdentifyingColumns(), base, issues);
        var relationship = model.getRelationships().get(mapping.getRelationship());
        String fromNode = relationship == null || relationship.getFrom() == null
                ? null
                : relationship.getFrom().getNode();
        String toNode = relationship == null || relationship.getTo() == null
                ? null
                : relationship.getTo().getNode();
        validateEnd(
                model,
                mappings,
                mapping,
                base,
                "from_node_identifier",
                mapping.getFromNodeIdentifier(),
                fromNode,
                issues);
        validateEnd(
                model, mappings, mapping, base, "to_node_identifier", mapping.getToNodeIdentifier(), toNode, issues);
    }

    private void validateEnd(
            GraphModel model,
            List<Mapping> mappings,
            RelationshipMapping mapping,
            Object[] base,
            String field,
            List<IdentifierMapping> identifiers,
            String nodeId,
            List<Issue> issues) {
        List<String> nodeTables = mappings.stream()
                .filter(it -> it instanceof NodeMapping)
                .map(it -> (NodeMapping) it)
                .filter(it -> java.util.Objects.equals(it.getNode(), nodeId))
                .map(NodeMapping::getTable)
                .distinct()
                .collect(java.util.stream.Collectors.toList());
        for (int i = 0; i < identifiers.size(); i++) {
            var identifier = identifiers.get(i);
            Object[] path = path(base, field, i);
            check(
                    model,
                    mapping.getTable(),
                    identifier.getRelationshipColumn(),
                    path(path, "relationship_column"),
                    issues);
            String nodeColumn = identifier.getNodeColumn();
            if (nodeColumn == null) {
                continue;
            }
            for (String table : nodeTables) {
                check(model, table, nodeColumn, path(path, "node_column"), issues);
            }
        }
    }

    private static Object[] path(Object[] base, Object... more) {
        Object[] result = new Object[base.length + more.length];
        System.arraycopy(base, 0, result, 0, base.length);
        System.arraycopy(more, 0, result, base.length, more.length);
        return result;
    }

    private void check(GraphModel model, String tableId, String column, Object[] path, List<Issue> issues) {
        var table = model.getExtensions().getDataSourceTables().get(tableId);
        if (table == null
                || table.getColumns().stream().anyMatch(it -> it.getName().equals(column))) {
            return;
        }
        issues.add(new Issue(
                "unknown_mapping_column",
                "Column '" + column + "' is not a column of table '" + tableId + "'",
                Issue.jsonPointerOf(path),
                Map.of("table", tableId, "column", column)));
    }
}
