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
package org.neo4j.spec.graph.codec.format;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;

/** The {@code schema}, {@code version} and {@code id} of a model are required, as in the Kotlin library. */
class GraphModelRequiredFieldsTest {
    private static final String SCHEMA = "\"schema\": \"https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json\"";

    @Test
    void decodesWithEveryRequiredField() {
        assertDoesNotThrow(
                () -> GraphSpec.json().decodeFromString("{" + SCHEMA + ", \"version\": \"1\", \"id\": \"m\"}"));
    }

    @Test
    void rejectsMissingSchema() {
        assertThrows(IllegalArgumentException.class, () -> GraphSpec.json()
                .decodeFromString("{\"version\": \"1\", \"id\": \"m\"}"));
        assertThrows(
                IllegalArgumentException.class, () -> GraphSpec.yaml().decodeFromString("version: \"1\"\nid: m\n"));
    }

    @Test
    void rejectsMissingVersion() {
        assertThrows(IllegalArgumentException.class, () -> GraphSpec.json()
                .decodeFromString("{" + SCHEMA + ", \"id\": \"m\"}"));
    }

    @Test
    void rejectsMissingId() {
        assertThrows(IllegalArgumentException.class, () -> GraphSpec.json()
                .decodeFromString("{" + SCHEMA + ", \"version\": \"1\"}"));
    }
}
