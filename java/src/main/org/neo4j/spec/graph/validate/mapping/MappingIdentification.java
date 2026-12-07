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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * The mappings of a model identify nodes and relationships either by properties or by columns, never both. The first
 * identifying field, in mapping set then list order, fixes the style, and every field of the other style is reported.
 */
public final class MappingIdentification implements Validation {
    public static final MappingIdentification INSTANCE = new MappingIdentification();

    private static final String PROPERTIES = "properties";
    private static final String COLUMNS = "columns";

    private MappingIdentification() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        String style = null;
        for (var field : fields(model)) {
            if (style == null) {
                style = field.style;
            } else if (!field.style.equals(style)) {
                issues.add(new Issue(
                        "mixed_mapping_identification",
                        "Mappings are identified by " + style + ", so this one can't be identified by " + field.style,
                        Issue.jsonPointerOf(field.path),
                        Map.of("style", style)));
            }
        }
    }

    private static List<Field> fields(GraphModel model) {
        var result = new ArrayList<Field>();
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                var mapping = mappings.get(index);
                Object[] base = {"extensions", "data_source_mappings", entry.getKey(), index};
                List<String> properties;
                List<String> columns;
                if (mapping instanceof NodeMapping) {
                    properties = ((NodeMapping) mapping).getIdentifyingProperties();
                    columns = ((NodeMapping) mapping).getIdentifyingColumns();
                } else if (mapping instanceof RelationshipMapping) {
                    properties = ((RelationshipMapping) mapping).getIdentifyingProperties();
                    columns = ((RelationshipMapping) mapping).getIdentifyingColumns();
                } else {
                    continue;
                }
                if (!properties.isEmpty()) {
                    result.add(new Field(PROPERTIES, path(base, "identifying_properties")));
                }
                if (!columns.isEmpty()) {
                    result.add(new Field(COLUMNS, path(base, "identifying_columns")));
                }
                if (!(mapping instanceof RelationshipMapping)) {
                    continue;
                }
                var relationship = (RelationshipMapping) mapping;
                identifiers(result, base, "from_node_identifier", relationship.getFromNodeIdentifier());
                identifiers(result, base, "to_node_identifier", relationship.getToNodeIdentifier());
            }
        }
        return result;
    }

    private static void identifiers(List<Field> result, Object[] base, String field, List<IdentifierMapping> list) {
        for (int i = 0; i < list.size(); i++) {
            var identifier = list.get(i);
            if (identifier.getNodeProperty() != null) {
                result.add(new Field(PROPERTIES, path(base, field, i, "node_property")));
            }
            if (identifier.getNodeColumn() != null) {
                result.add(new Field(COLUMNS, path(base, field, i, "node_column")));
            }
        }
    }

    private static Object[] path(Object[] base, Object... more) {
        Object[] result = new Object[base.length + more.length];
        System.arraycopy(base, 0, result, 0, base.length);
        System.arraycopy(more, 0, result, base.length, more.length);
        return result;
    }

    private static final class Field {
        final String style;
        final Object[] path;

        Field(String style, Object[] path) {
            this.style = style;
            this.path = path;
        }
    }
}
