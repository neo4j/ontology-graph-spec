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
package org.neo4j.spec.graph.model;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.neo4j.spec.graph.codec.schema.SchemaMap;
import org.neo4j.spec.graph.migrate.MigrationPath;

class VersionExceptionTest {

    private final MigrationPath path = new MigrationPath(Map.of());

    @Test
    void missingSchemaThrowsVersionException() {
        assertThrows(
                VersionException.class, () -> path.migrate(new SchemaMap(), Type.GRAPH_SPEC, "1.1.0", Type.GRAPH_SPEC));
    }

    @Test
    void unparseableSchemaThrowsVersionException() {
        SchemaMap schema = new SchemaMap();
        schema.set("schema", "/");
        assertThrows(VersionException.class, () -> path.migrate(schema, Type.GRAPH_SPEC, "1.1.0", Type.GRAPH_SPEC));
    }

    @Test
    void unsupportedMigrationThrowsVersionException() {
        SchemaMap schema = new SchemaMap();
        schema.set("schema", "https://neo4j.com/docs/ontology-graph-spec/9.0.0/schema.json");
        assertThrows(VersionException.class, () -> path.migrate(schema, Type.GRAPH_SPEC, "1.1.0", Type.GRAPH_SPEC));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/", "schema.json", "not-a-version", "https://example.com/1.0/schema.json", "1.0.x"})
    void parseSchemaVersionRejectsMalformedVersions(String input) {
        assertThrows(VersionException.class, () -> Version.parseSchemaVersion(input));
    }

    @Test
    void isAnIllegalArgumentException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> path.migrate(new SchemaMap(), Type.GRAPH_SPEC, "1.1.0", Type.GRAPH_SPEC));
    }
}
