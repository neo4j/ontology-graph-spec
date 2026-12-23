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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;

class GraphSpecV2_0GraphSpecV1_2Test {
    private static String document(String mappings) {
        return """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
                  "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
                  "extensions": { "data_source_mappings": { "load": [ %s ] } }
                }
                """.formatted(mappings);
    }

    private static final String IDENTIFIED = document("""
            { "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id" } }, "identifying_properties": ["id"] },
            {
              "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
              "from_node_identifier": [ { "node_property": "id", "relationship_column": "from_id" } ],
              "to_node_identifier": [ { "node_property": "id", "relationship_column": "to_id" } ]
            }
            """);

    private static String encode(String json, String version) {
        var model = GraphSpec.json().decodeFromString(json);
        return GraphSpec.json().encodeToString(model, Type.GRAPH_SPEC, version);
    }

    @Test
    void identifiersMoveBackToKeyAndTargetMappings() {
        var encoded = encode(IDENTIFIED, Version.V1_2);
        assertTrue(encoded.contains("/1.2.0/schema.json"));
        assertTrue(encoded.contains("\"key\""));
        assertTrue(encoded.contains("\"from_node\""));
        assertTrue(encoded.contains("\"to_node\""));
        assertFalse(encoded.contains("identifying_properties"));
        assertFalse(encoded.contains("from_node_identifier"));
    }

    @Test
    void propertyNamesAreWrittenAsThePropertyId() {
        var encoded = encode(IDENTIFIED, Version.V1_2);
        assertTrue(encoded.contains("\"name\": \"id\""));
    }

    @Test
    void a120DocumentRoundTrips() {
        var encoded = encode(IDENTIFIED, Version.V1_2);
        assertEquals(
                GraphSpec.json().decodeFromString(IDENTIFIED), GraphSpec.json().decodeFromString(encoded));
    }

    @Test
    void migratesDownTo100() {
        assertTrue(encode(IDENTIFIED, Version.V1).contains("/1.0.0/schema.json"));
    }

    @Test
    void identifyingColumnsCantBeMigrated() {
        var json = document("""
                { "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["id"] }
                """);
        assertThrows(IllegalArgumentException.class, () -> encode(json, Version.V1_2));
    }

    @Test
    void nodeColumnIdentifiersCantBeMigrated() {
        var json = document("""
                { "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
                  "from_node_identifier": [ { "node_column": "id", "relationship_column": "from_id" } ] }
                """);
        assertThrows(IllegalArgumentException.class, () -> encode(json, Version.V1_2));
    }
}
