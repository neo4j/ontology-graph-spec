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

import static java.util.Map.entry;
import static org.neo4j.spec.graph.codec.schema.SchemaElements.schemaMapOf;

import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.codec.schema.SchemaElement;
import org.neo4j.spec.graph.codec.schema.SchemaList;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.Migration;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;
import org.neo4j.spec.graph.validate.Issue;

/**
 * The reverse of {@link GraphSpecV1_2GraphSpecV2_0}: writes each property's id as its {@code name}, moves
 * {@code identifying_properties} of node and relationship mappings back to {@code key}, and the
 * {@code from_node_identifier} and {@code to_node_identifier} of relationship mappings back to {@code from_node} and
 * {@code to_node}, one property per identifier. 1.2.0 can only identify by properties, so a mapping with
 * {@code identifying_columns} or an identifier with a {@code node_column} can't be migrated and is rejected, as is any
 * tool, which 1.2.0 can't express.
 */
public final class GraphSpecV2_0GraphSpecV1_2 extends Migration {
    public GraphSpecV2_0GraphSpecV1_2() {
        super(Type.GRAPH_SPEC, Version.V2_0, Type.GRAPH_SPEC, Version.V1_2);
    }

    @Override
    public SchemaMap migrate(SchemaMap schema) {
        restorePropertyNames(schema);
        rejectTools(schema, "extensions", "");
        for (String collection : List.of("nodes", "relationships")) {
            SchemaMap entities = schema.mapOrNull(collection);
            if (entities == null) {
                continue;
            }
            for (Map.Entry<String, SchemaElement> entity : entities.entrySet()) {
                if (entity.getValue() instanceof SchemaMap) {
                    rejectTools(
                            (SchemaMap) entity.getValue(),
                            "extensions",
                            Issue.jsonPointerOf(collection, entity.getKey()));
                }
            }
        }
        SchemaMap extensions = schema.mapOrNull("extensions");
        SchemaMap sets = extensions == null ? null : extensions.mapOrNull("data_source_mappings");
        if (sets == null) {
            return schema;
        }
        for (Map.Entry<String, SchemaElement> set : sets.entrySet()) {
            if (!(set.getValue() instanceof SchemaList)) {
                continue;
            }
            List<SchemaElement> mappings = ((SchemaList) set.getValue()).getContent();
            for (int index = 0; index < mappings.size(); index++) {
                if (mappings.get(index) instanceof SchemaMap) {
                    migrateMapping(
                            (SchemaMap) mappings.get(index),
                            Issue.jsonPointerOf("extensions", "data_source_mappings", set.getKey(), index));
                }
            }
        }
        return schema;
    }

    private static void restorePropertyNames(SchemaMap schema) {
        for (String entityType : List.of("nodes", "relationships")) {
            SchemaMap entities = schema.mapOrNull(entityType);
            if (entities == null) {
                continue;
            }
            for (SchemaElement entityElement : entities.values()) {
                if (!(entityElement instanceof SchemaMap)) {
                    continue;
                }
                SchemaMap properties = ((SchemaMap) entityElement).mapOrNull("properties");
                if (properties == null) {
                    continue;
                }
                for (Map.Entry<String, SchemaElement> propertyEntry : properties.entrySet()) {
                    if (!(propertyEntry.getValue() instanceof SchemaMap)) {
                        continue;
                    }
                    SchemaMap property = (SchemaMap) propertyEntry.getValue();
                    if (!property.containsKey("name")) {
                        property.set("name", propertyEntry.getKey());
                    }
                }
            }
        }
    }

    /** 1.2.0 has no tools, so any in the extensions of {@code owner} can't be migrated. */
    private static void rejectTools(SchemaMap owner, String key, String ownerPath) {
        SchemaMap extensions = owner.mapOrNull(key);
        SchemaMap tools = extensions == null ? null : extensions.mapOrNull("tools");
        if (tools == null) {
            return;
        }
        for (Map.Entry<String, SchemaElement> tool : tools.entrySet()) {
            throw new IllegalArgumentException("Tool "
                    + ownerPath
                    + Issue.jsonPointerOf("extensions", "tools", tool.getKey())
                    + " can't be expressed in 1.2.0");
        }
    }

    private static void migrateMapping(SchemaMap mapping, String path) {
        String type = mapping.stringOrNull("type");
        if (!"NODE".equals(type) && !"RELATIONSHIP".equals(type)) {
            return;
        }
        SchemaList columns = mapping.listOrNull("identifying_columns");
        if (columns != null && !columns.getContent().isEmpty()) {
            throw new IllegalArgumentException(
                    "Mapping " + path + " identifies by columns, which 1.2.0 doesn't support");
        }
        mapping.remove("identifying_columns");
        mapping.remove("key");
        SchemaList properties = mapping.listOrNull("identifying_properties");
        if (properties != null) {
            mapping.remove("identifying_properties");
            if (!properties.getContent().isEmpty()) {
                mapping.put("key", properties);
            }
        }
        if ("RELATIONSHIP".equals(type)) {
            migrateIdentifiers(mapping, "from_node", path);
            migrateIdentifiers(mapping, "to_node", path);
        }
    }

    private static void migrateIdentifiers(SchemaMap mapping, String field, String path) {
        List<SchemaMap> identifiers = mapping.listOfMapsOrNull(field + "_identifier");
        mapping.remove(field + "_identifier");
        SchemaMap properties = schemaMapOf();
        if (identifiers != null) {
            for (SchemaMap identifier : identifiers) {
                if (identifier.stringOrNull("node_column") != null) {
                    throw new IllegalArgumentException("Mapping " + path + " " + field
                            + "_identifier identifies by a node column, which 1.2.0 doesn't support");
                }
                properties.set(
                        identifier.string("node_property"),
                        schemaMapOf(entry("column", identifier.literal("relationship_column"))));
            }
        }
        mapping.set(field, properties.size() == 0 ? schemaMapOf() : schemaMapOf(entry("properties", properties)));
    }
}
