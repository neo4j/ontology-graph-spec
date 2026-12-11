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
package org.neo4j.spec.graph.migrate.migration;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.neo4j.spec.graph.codec.schema.SchemaElement;
import org.neo4j.spec.graph.codec.schema.SchemaList;
import org.neo4j.spec.graph.codec.schema.SchemaLiteral;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.Migration;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;

/**
 * Replaces the types removed in 3.0.0 with the closest remaining type, in property {@code type} and in the
 * {@code suggested} and {@code supported} types of data source table columns.
 *
 * <p>{@code FLOAT32} becomes {@code FLOAT}, {@code INTEGER8}, {@code INTEGER16} and {@code INTEGER32} become
 * {@code INTEGER}, their {@code LIST<...>} forms become the matching {@code LIST<...>} of the replacement, and
 * {@code LIST<ANY>} becomes {@code ANY}. {@code VECTOR<...>} types are unchanged. After mapping, {@code supported} is
 * deduplicated keeping the first occurrence.
 */
public final class GraphSpecV2_0GraphSpecV3_0 extends Migration {
    public GraphSpecV2_0GraphSpecV3_0() {
        super(Type.GRAPH_SPEC, Version.V2_0, Type.GRAPH_SPEC, Version.V3_0);
    }

    @Override
    public SchemaMap migrate(SchemaMap schema) {
        migrateEntities(schema, "nodes");
        migrateEntities(schema, "relationships");
        SchemaMap extensions = schema.mapOrNull("extensions");
        SchemaMap tables = extensions == null ? null : extensions.mapOrNull("data_source_tables");
        if (tables == null) {
            return schema;
        }
        for (SchemaElement table : tables.values()) {
            SchemaList columns = table instanceof SchemaMap ? ((SchemaMap) table).listOrNull("columns") : null;
            if (columns == null) {
                continue;
            }
            for (SchemaElement column : columns.getContent()) {
                if (column instanceof SchemaMap) {
                    migrateColumn((SchemaMap) column);
                }
            }
        }
        return schema;
    }

    private static void migrateEntities(SchemaMap schema, String entityType) {
        SchemaMap entities = schema.mapOrNull(entityType);
        if (entities == null) {
            return;
        }
        for (SchemaElement entity : entities.values()) {
            SchemaMap properties = entity instanceof SchemaMap ? ((SchemaMap) entity).mapOrNull("properties") : null;
            if (properties == null) {
                continue;
            }
            for (SchemaElement property : properties.values()) {
                if (property instanceof SchemaMap) {
                    migrateType((SchemaMap) property, "type");
                }
            }
        }
    }

    private static void migrateColumn(SchemaMap column) {
        migrateType(column, "suggested");
        SchemaList supported = column.listOrNull("supported");
        if (supported == null) {
            return;
        }
        List<SchemaElement> content = supported.getContent();
        Set<String> seen = new HashSet<>();
        for (int index = 0; index < content.size(); index++) {
            if (!(content.get(index) instanceof SchemaLiteral)) {
                continue;
            }
            SchemaLiteral literal = (SchemaLiteral) content.get(index);
            String type = map(literal.getString());
            if (!seen.add(type)) {
                content.remove(index);
                index--;
            } else if (!type.equals(literal.getString())) {
                content.set(index, new SchemaLiteral(type, literal.getIdentifier(), literal.isString()));
            }
        }
    }

    private static void migrateType(SchemaMap map, String key) {
        SchemaLiteral literal = map.literalOrNull(key);
        if (literal == null) {
            return;
        }
        String type = map(literal.getString());
        if (!type.equals(literal.getString())) {
            map.set(key, type);
        }
    }

    private static String map(String type) {
        switch (type) {
            case "FLOAT32":
                return "FLOAT";
            case "LIST<FLOAT32>":
                return "LIST<FLOAT>";
            case "INTEGER8":
            case "INTEGER16":
            case "INTEGER32":
                return "INTEGER";
            case "LIST<INTEGER8>":
            case "LIST<INTEGER16>":
            case "LIST<INTEGER32>":
                return "LIST<INTEGER>";
            case "LIST<ANY>":
                return "ANY";
            default:
                return type;
        }
    }
}
