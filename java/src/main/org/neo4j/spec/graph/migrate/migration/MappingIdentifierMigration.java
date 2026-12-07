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

import org.neo4j.spec.graph.codec.schema.SchemaElement;
import org.neo4j.spec.graph.codec.schema.SchemaList;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.Migration;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;

/**
 * Moves the deprecated {@code key} of node and relationship mappings to {@code identifying_properties}.
 */
public final class MappingIdentifierMigration extends Migration {
    public MappingIdentifierMigration() {
        super(Type.GRAPH_SPEC, Version.V1_2, Type.GRAPH_SPEC, Version.V1_3);
    }

    @Override
    public SchemaMap migrate(SchemaMap schema) {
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

    private static void migrateMapping(SchemaMap mapping) {
        String type = mapping.stringOrNull("type");
        if (!"NODE".equals(type) && !"RELATIONSHIP".equals(type)) {
            return;
        }
        SchemaList key = mapping.listOrNull("key");
        if (key == null) {
            return;
        }
        mapping.remove("key");
        if (!key.getContent().isEmpty() && !mapping.containsKey("identifying_properties")) {
            mapping.put("identifying_properties", key);
        }
    }
}
