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
package org.neo4j.spec.graph.model.extension.mapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.codec.format.JsonFormat;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.relationship.Relationship;

/** Converts the node and relationship mappings of a model between identification by properties and by columns. */
public final class MappingIdentifications {
    private MappingIdentifications() {}

    /**
     * Returns a copy of the model whose node and relationship mappings identify rows by {@code target}: property ids
     * are swapped for the columns mapped to them, or columns for the first property mapped from them. Relationship
     * node identifiers are resolved through the single node mapping of the end node in the same mapping set. The model
     * itself is left unchanged.
     *
     * @throws MappingConversionException when a property or column has no counterpart, or an end node doesn't have
     *     exactly one node mapping in the set.
     */
    public static GraphModel convertMappingIdentification(GraphModel model, MappingIdentification target) {
        JsonFormat format = JsonFormat.getDefault();
        GraphModel copy = format.decodeModelFromString(format.encodeModelToString(model));
        for (Map.Entry<String, List<Mapping>> entry :
                copy.getExtensions().getDataSourceMappings().entrySet()) {
            String setId = entry.getKey();
            List<Mapping> mappings = entry.getValue();
            List<NodeMapping> nodeMappings = new ArrayList<>();
            for (Mapping mapping : mappings) {
                if (mapping instanceof NodeMapping) nodeMappings.add((NodeMapping) mapping);
            }
            for (int index = 0; index < mappings.size(); index++) {
                Mapping mapping = mappings.get(index);
                String at = "mapping " + index + " of '" + setId + "'";
                if (mapping instanceof NodeMapping) {
                    NodeMapping node = (NodeMapping) mapping;
                    convertIdentifying(
                            node.getProperties(),
                            node.getIdentifyingProperties(),
                            node.getIdentifyingColumns(),
                            target,
                            at);
                } else if (mapping instanceof RelationshipMapping) {
                    RelationshipMapping rel = (RelationshipMapping) mapping;
                    convertIdentifying(
                            rel.getProperties(),
                            rel.getIdentifyingProperties(),
                            rel.getIdentifyingColumns(),
                            target,
                            at);
                    Relationship relationship = copy.getRelationships().get(rel.getRelationship());
                    convertIdentifiers(
                            rel.getFromNodeIdentifier(),
                            relationship == null || relationship.getFrom() == null
                                    ? null
                                    : relationship.getFrom().getNode(),
                            nodeMappings,
                            target,
                            at);
                    convertIdentifiers(
                            rel.getToNodeIdentifier(),
                            relationship == null || relationship.getTo() == null
                                    ? null
                                    : relationship.getTo().getNode(),
                            nodeMappings,
                            target,
                            at);
                }
            }
        }
        return copy;
    }

    private static void convertIdentifying(
            Map<String, PropertyMapping> properties,
            List<String> identifyingProperties,
            List<String> identifyingColumns,
            MappingIdentification target,
            String at) {
        if (target == MappingIdentification.COLUMNS) {
            List<String> columns = new ArrayList<>();
            for (String property : identifyingProperties) columns.add(column(properties, property, at));
            identifyingProperties.clear();
            for (String column : columns) {
                if (!identifyingColumns.contains(column)) identifyingColumns.add(column);
            }
        } else {
            List<String> ids = new ArrayList<>();
            for (String column : identifyingColumns) ids.add(property(properties, column, at));
            identifyingColumns.clear();
            for (String id : ids) {
                if (!identifyingProperties.contains(id)) identifyingProperties.add(id);
            }
        }
    }

    private static void convertIdentifiers(
            List<IdentifierMapping> identifiers,
            String nodeId,
            List<NodeMapping> nodeMappings,
            MappingIdentification target,
            String at) {
        List<IdentifierMapping> pending = new ArrayList<>();
        for (IdentifierMapping identifier : identifiers) {
            if (target == MappingIdentification.COLUMNS
                    ? identifier.getNodeProperty() != null
                    : identifier.getNodeColumn() != null) {
                pending.add(identifier);
            }
        }
        if (pending.isEmpty()) return;
        List<NodeMapping> candidates = new ArrayList<>();
        for (NodeMapping node : nodeMappings) {
            if (java.util.Objects.equals(node.getNode(), nodeId)) candidates.add(node);
        }
        if (candidates.size() != 1) {
            throw new MappingConversionException("The end node '" + nodeId + "' of " + at + " has " + candidates.size()
                    + " node mappings in the same set, expected exactly one");
        }
        NodeMapping node = candidates.get(0);
        String in = "node '" + nodeId + "' in " + at;
        for (IdentifierMapping identifier : pending) {
            if (target == MappingIdentification.COLUMNS) {
                identifier.setNodeColumn(column(node.getProperties(), identifier.getNodeProperty(), in));
                identifier.setNodeProperty(null);
            } else {
                identifier.setNodeProperty(property(node.getProperties(), identifier.getNodeColumn(), in));
                identifier.setNodeColumn(null);
            }
        }
    }

    private static String column(Map<String, PropertyMapping> properties, String property, String at) {
        PropertyMapping mapping = properties.get(property);
        if (mapping == null || mapping.getColumn() == null) {
            throw new MappingConversionException("Property '" + property + "' of " + at + " isn't mapped to a column");
        }
        return mapping.getColumn();
    }

    private static String property(Map<String, PropertyMapping> properties, String column, String at) {
        for (Map.Entry<String, PropertyMapping> entry : properties.entrySet()) {
            if (column.equals(entry.getValue().getColumn())) return entry.getKey();
        }
        throw new MappingConversionException("Column '" + column + "' of " + at + " isn't mapped to a property");
    }
}
