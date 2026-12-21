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
import org.neo4j.spec.graph.codec.schema.SchemaLiteral;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.Migration;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;
import org.neo4j.spec.graph.validate.length.StringLength;

public final class GraphSpecV3_1GraphSpecV3_0 extends Migration {
    public GraphSpecV3_1GraphSpecV3_0() {
        super(Type.GRAPH_SPEC, Version.V3_1, Type.GRAPH_SPEC, Version.V3_0);
    }

    @Override
    public SchemaMap migrate(SchemaMap schema) {
        truncateEntities(schema, "nodes");
        truncateEntities(schema, "relationships");
        truncateTools(schema.mapOrNull("extensions"));
        return schema;
    }

    private static void truncateEntities(SchemaMap schema, String entityType) {
        SchemaMap entities = schema.mapOrNull(entityType);
        if (entities == null) {
            return;
        }
        for (SchemaElement entity : entities.values()) {
            if (!(entity instanceof SchemaMap)) {
                continue;
            }
            SchemaMap map = (SchemaMap) entity;
            truncateDescription(map);
            truncateTools(map.mapOrNull("extensions"));
            SchemaMap properties = map.mapOrNull("properties");
            if (properties == null) {
                continue;
            }
            for (SchemaElement property : properties.values()) {
                if (property instanceof SchemaMap) {
                    truncateDescription((SchemaMap) property);
                }
            }
        }
    }

    private static void truncateTools(SchemaMap extensions) {
        SchemaMap tools = extensions == null ? null : extensions.mapOrNull("tools");
        if (tools == null) {
            return;
        }
        for (SchemaElement tool : tools.values()) {
            if (tool instanceof SchemaMap) {
                truncateDescription((SchemaMap) tool);
            }
        }
    }

    private static void truncateDescription(SchemaMap map) {
        SchemaLiteral literal = map.literalOrNull("description");
        if (literal == null) {
            return;
        }
        String value = literal.getString();
        int max = StringLength.INSTANCE.LEGACY_DESCRIPTION_LENGTH;
        if (value.codePointCount(0, value.length()) <= max) {
            return;
        }
        String truncated = value.codePoints()
                .limit(max)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        map.set("description", new SchemaLiteral(truncated, literal.getIdentifier(), literal.isString()));
    }
}
