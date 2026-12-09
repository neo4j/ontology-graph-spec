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
import static org.neo4j.spec.graph.codec.schema.SchemaElements.schemaListOf;
import static org.neo4j.spec.graph.codec.schema.SchemaElements.schemaMapOf;

import java.util.ArrayList;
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
 * Drops the {@code name} of properties, whose id is their name in 2.0.0. A name that differs from the property id
 * is rejected, as there is nowhere to keep it.
 *
 * Moves the deprecated {@code key} of node and relationship mappings to {@code identifying_properties}, and the
 * deprecated {@code from_node} and {@code to_node} of relationship mappings to {@code from_node_identifier} and
 * {@code to_node_identifier}, one identifier per property. The {@code label} of a target mapping is dropped.
 */
public final class GraphSpecV1_2GraphSpecV2_0 extends Migration {
    public GraphSpecV1_2GraphSpecV2_0() {
        super(Type.GRAPH_SPEC, Version.V1_2, Type.GRAPH_SPEC, Version.V2_0);
    }

    @Override
    public SchemaMap migrate(SchemaMap schema) {
        migrateProperties(schema);
        SchemaMap extensions = schema.mapOrNull("extensions");
        SchemaMap sets = extensions == null ? null : extensions.mapOrNull("data_source_mappings");
        if (sets == null) {
            return schema;
        }
        for (SchemaElement set : sets.values()) {
            if (!(set instanceof SchemaList)) {
                continue;
            }
            for (SchemaElement mapping : ((SchemaList) set).getContent()) {
                if (mapping instanceof SchemaMap) {
                    migrateMapping((SchemaMap) mapping);
                }
            }
        }
        return schema;
    }

    private static void migrateProperties(SchemaMap schema) {
        for (String entityType : List.of("nodes", "relationships")) {
            SchemaMap entities = schema.mapOrNull(entityType);
            if (entities == null) {
                continue;
            }
            for (Map.Entry<String, SchemaElement> entity : entities.entrySet()) {
                if (!(entity.getValue() instanceof SchemaMap)) {
                    continue;
                }
                SchemaMap properties = ((SchemaMap) entity.getValue()).mapOrNull("properties");
                if (properties == null) {
                    continue;
                }
                for (Map.Entry<String, SchemaElement> propertyEntry : properties.entrySet()) {
                    if (!(propertyEntry.getValue() instanceof SchemaMap)) {
                        continue;
                    }
                    String propertyId = propertyEntry.getKey();
                    SchemaMap property = (SchemaMap) propertyEntry.getValue();
                    String name = property.stringOrNull("name");
                    if (name != null && !name.equals(propertyId)) {
                        String path =
                                Issue.jsonPointerOf(entityType, entity.getKey(), "properties", propertyId, "name");
                        throw new IllegalArgumentException("Property '" + propertyId + "' at " + path + " has name '"
                                + name + "', but in 2.0.0 a property's id is its name");
                    }
                    property.remove("name");
                }
            }
        }
    }

    private static void migrateMapping(SchemaMap mapping) {
        String type = mapping.stringOrNull("type");
        if (!"NODE".equals(type) && !"RELATIONSHIP".equals(type)) {
            return;
        }
        SchemaList key = mapping.listOrNull("key");
        if (key != null) {
            mapping.remove("key");
            if (!key.getContent().isEmpty() && !mapping.containsKey("identifying_properties")) {
                mapping.put("identifying_properties", key);
            }
        }
        if ("RELATIONSHIP".equals(type)) {
            migrateTarget(mapping, "from_node");
            migrateTarget(mapping, "to_node");
        }
    }

    private static void migrateTarget(SchemaMap mapping, String field) {
        SchemaMap target = mapping.mapOrNull(field);
        if (target == null) {
            return;
        }
        mapping.remove(field);
        Map<String, SchemaMap> properties = target.mapOfMapsOrNull("properties");
        List<Object> identifiers = new ArrayList<>();
        if (properties != null) {
            for (Map.Entry<String, SchemaMap> property : properties.entrySet()) {
                identifiers.add(schemaMapOf(
                        entry("node_property", property.getKey()),
                        entry("relationship_column", property.getValue().literal("column"))));
            }
        }
        String identifierField = field + "_identifier";
        if (!identifiers.isEmpty() && !mapping.containsKey(identifierField)) {
            mapping.put(identifierField, schemaListOf(identifiers.toArray()));
        }
    }
}
