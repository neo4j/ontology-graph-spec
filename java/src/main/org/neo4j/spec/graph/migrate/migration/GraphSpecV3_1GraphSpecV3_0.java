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
        for (String[] path : DESCRIPTION_PATHS) {
            truncateAt(schema, path, 0);
        }
        return schema;
    }

    private static void truncateAt(SchemaMap map, String[] path, int index) {
        String key = path[index];
        if (index == path.length - 1) {
            truncateDescription(map, key);
            return;
        }
        if ("*".equals(key)) {
            for (SchemaElement child : map.values()) {
                if (child instanceof SchemaMap) {
                    truncateAt((SchemaMap) child, path, index + 1);
                }
            }
        } else {
            SchemaMap child = map.mapOrNull(key);
            if (child != null) {
                truncateAt(child, path, index + 1);
            }
        }
    }

    private static void truncateDescription(SchemaMap map, String key) {
        SchemaLiteral literal = map.literalOrNull(key);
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
        map.set(key, new SchemaLiteral(truncated, literal.getIdentifier(), literal.isString()));
    }

    private static final String[][] DESCRIPTION_PATHS = {
        {"nodes", "*", "description"},
        {"nodes", "*", "properties", "*", "description"},
        {"nodes", "*", "extensions", "tools", "*", "description"},
        {"relationships", "*", "description"},
        {"relationships", "*", "properties", "*", "description"},
        {"relationships", "*", "extensions", "tools", "*", "description"},
        {"extensions", "tools", "*", "description"}
    };
}
