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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.codec.schema.SchemaElement;
import org.neo4j.spec.graph.codec.schema.SchemaList;
import org.neo4j.spec.graph.codec.schema.SchemaLiteral;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.Migration;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;

/**
 * Re-keys properties by their {@code name}, which is the property id in 2.0.0, rewriting every reference to them. A
 * name that is absent or blank keeps the property id. Two properties whose names collide are rejected.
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
        Map<String, Map<String, String>> nodeRenames = migrateEntityProperties(schema, "nodes");
        Map<String, Map<String, String>> relationshipRenames = migrateEntityProperties(schema, "relationships");
        migrateMappingReferences(schema, nodeRenames, relationshipRenames);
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

    private static Map<String, Map<String, String>> migrateEntityProperties(SchemaMap schema, String entityType) {
        SchemaMap entities = schema.mapOrNull(entityType);
        Map<String, Map<String, String>> renames = new LinkedHashMap<>();
        if (entities == null) {
            return renames;
        }
        for (Map.Entry<String, SchemaElement> entityEntry : entities.entrySet()) {
            if (!(entityEntry.getValue() instanceof SchemaMap entity)) {
                continue;
            }
            SchemaMap properties = entity.mapOrNull("properties");
            if (properties == null) {
                continue;
            }
            Map<String, SchemaElement> rekeyed = new LinkedHashMap<>();
            Map<String, String> owners = new LinkedHashMap<>();
            Map<String, String> rename = new LinkedHashMap<>();
            for (Map.Entry<String, SchemaElement> propertyEntry : properties.entrySet()) {
                String propertyId = propertyEntry.getKey();
                if (!(propertyEntry.getValue() instanceof SchemaMap property)) {
                    rekeyed.put(propertyId, propertyEntry.getValue());
                    continue;
                }
                String name = property.stringOrNull("name");
                if (name != null && name.isBlank()) {
                    name = null;
                }
                property.remove("name");
                String newId = name != null ? name : propertyId;
                String previous = owners.put(newId, propertyId);
                if (previous != null) {
                    throw new IllegalArgumentException("Properties '" + previous + "' and '" + propertyId + "' on "
                            + entityType + " '" + entityEntry.getKey() + "' both use the name '" + newId + "'");
                }
                rekeyed.put(newId, property);
                if (!newId.equals(propertyId)) {
                    rename.put(propertyId, newId);
                }
            }
            properties.getContent().clear();
            properties.getContent().putAll(rekeyed);
            rekeyEntityReferences(entity, rename);
            renames.put(entityEntry.getKey(), rename);
        }
        return renames;
    }

    private static void rekeyEntityReferences(SchemaMap entity, Map<String, String> renames) {
        if (renames.isEmpty()) {
            return;
        }
        SchemaMap constraints = entity.mapOrNull("constraints");
        if (constraints != null) {
            for (SchemaElement element : constraints.values()) {
                if (element instanceof SchemaMap constraint) {
                    rekeyPropertyList(constraint, renames);
                }
            }
        }
        SchemaMap extensions = entity.mapOrNull("extensions");
        SchemaMap indexes = extensions == null ? null : extensions.mapOrNull("indexes");
        if (indexes != null) {
            for (SchemaElement element : indexes.values()) {
                if (element instanceof SchemaMap index) {
                    rekeyPropertyList(index, renames);
                }
            }
        }
    }

    private static void rekeyPropertyList(SchemaMap element, Map<String, String> renames) {
        SchemaList properties = element.listOrNull("properties");
        if (properties != null) {
            rekeyList(properties, renames);
        }
    }

    private static void rekeyList(SchemaList list, Map<String, String> renames) {
        List<SchemaElement> content = list.getContent();
        for (int index = 0; index < content.size(); index++) {
            if (!(content.get(index) instanceof SchemaLiteral literal)) {
                continue;
            }
            String newId = renames.get(literal.getString());
            if (newId != null) {
                content.set(index, new SchemaLiteral(newId, literal.getIdentifier(), literal.isString()));
            }
        }
    }

    private static void migrateMappingReferences(
            SchemaMap schema,
            Map<String, Map<String, String>> nodeRenames,
            Map<String, Map<String, String>> relationshipRenames) {
        SchemaMap extensions = schema.mapOrNull("extensions");
        SchemaMap sets = extensions == null ? null : extensions.mapOrNull("data_source_mappings");
        if (sets == null) {
            return;
        }
        Map<String, SchemaMap> relationships = schema.mapOfMapsOrNull("relationships");
        if (relationships == null) {
            relationships = Map.of();
        }
        for (SchemaElement set : sets.values()) {
            if (!(set instanceof SchemaList mappings)) {
                continue;
            }
            for (SchemaElement mappingElement : mappings.getContent()) {
                if (!(mappingElement instanceof SchemaMap mapping)) {
                    continue;
                }
                String type = mapping.stringOrNull("type");
                if ("NODE".equals(type)) {
                    String entityId = mapping.stringOrNull("node");
                    if (entityId != null) {
                        rekeyMapping(mapping, nodeRenames.getOrDefault(entityId, Map.of()));
                    }
                } else if ("RELATIONSHIP".equals(type)) {
                    String entityId = mapping.stringOrNull("relationship");
                    if (entityId == null) {
                        continue;
                    }
                    rekeyMapping(mapping, relationshipRenames.getOrDefault(entityId, Map.of()));
                    SchemaMap relationship = relationships.get(entityId);
                    Map<String, String> from =
                            nodeRenames.getOrDefault(relationshipNode(relationship, "from"), Map.of());
                    Map<String, String> to = nodeRenames.getOrDefault(relationshipNode(relationship, "to"), Map.of());
                    rekeyTarget(mapping, "from_node", from);
                    rekeyTarget(mapping, "to_node", to);
                    rekeyIdentifiers(mapping, "from_node_identifier", from);
                    rekeyIdentifiers(mapping, "to_node_identifier", to);
                }
            }
        }
    }

    private static String relationshipNode(SchemaMap relationship, String end) {
        if (relationship == null) {
            return "";
        }
        SchemaMap target = relationship.mapOrNull(end);
        String node = target == null ? null : target.stringOrNull("node");
        if (node == null) {
            return "";
        }
        return node.startsWith("#") ? node.substring(1) : node;
    }

    private static void rekeyMapping(SchemaMap mapping, Map<String, String> renames) {
        if (renames.isEmpty()) {
            return;
        }
        SchemaMap properties = mapping.mapOrNull("properties");
        if (properties != null) {
            rekeyMapKeys(properties, renames);
        }
        SchemaList key = mapping.listOrNull("key");
        if (key != null) {
            rekeyList(key, renames);
        }
        SchemaList identifying = mapping.listOrNull("identifying_properties");
        if (identifying != null) {
            rekeyList(identifying, renames);
        }
    }

    private static void rekeyTarget(SchemaMap mapping, String field, Map<String, String> renames) {
        if (renames.isEmpty()) {
            return;
        }
        SchemaMap target = mapping.mapOrNull(field);
        SchemaMap properties = target == null ? null : target.mapOrNull("properties");
        if (properties != null) {
            rekeyMapKeys(properties, renames);
        }
    }

    private static void rekeyIdentifiers(SchemaMap mapping, String field, Map<String, String> renames) {
        if (renames.isEmpty()) {
            return;
        }
        List<SchemaMap> identifiers = mapping.listOfMapsOrNull(field);
        if (identifiers == null) {
            return;
        }
        for (SchemaMap identifier : identifiers) {
            String property = identifier.stringOrNull("node_property");
            if (property == null) {
                continue;
            }
            String newId = renames.get(property);
            if (newId != null) {
                identifier.set("node_property", newId);
            }
        }
    }

    private static void rekeyMapKeys(SchemaMap map, Map<String, String> renames) {
        Map<String, SchemaElement> rekeyed = new LinkedHashMap<>();
        for (Map.Entry<String, SchemaElement> entry : map.entrySet()) {
            rekeyed.put(renames.getOrDefault(entry.getKey(), entry.getKey()), entry.getValue());
        }
        map.getContent().clear();
        map.getContent().putAll(rekeyed);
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
