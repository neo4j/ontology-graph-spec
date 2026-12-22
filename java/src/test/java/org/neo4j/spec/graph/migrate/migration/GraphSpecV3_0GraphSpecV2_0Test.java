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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;

class GraphSpecV3_0GraphSpecV2_0Test {
    private static final String DOCUMENT = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": {
                "a": {
                  "properties": {
                    "id": { "type": "STRING" },
                    "v": { "type": "VECTOR<FLOAT32>", "dimension": 3 },
                    "l": { "type": "LIST<INTEGER>" }
                  }
                }
              },
              "extensions": {
                "data_source_tables": {
                  "t": { "source": "s", "columns": [ { "name": "c", "suggested": "FLOAT", "supported": ["FLOAT", "STRING"] } ] }
                }
              }
            }
            """;

    private static String encode(String version) {
        return GraphSpec.json().encodeToString(GraphSpec.json().decodeFromString(DOCUMENT), Type.GRAPH_SPEC, version);
    }

    @Test
    void onlyTheVersionChangesWhenWriting200() {
        var encoded = encode(Version.V2_0);
        assertTrue(encoded.contains("/2.0.0/schema.json"));
        assertEquals(
                GraphSpec.json()
                        .encodeToString(GraphSpec.json().decodeFromString(DOCUMENT))
                        .replace("/3.1.0/", "/2.0.0/"),
                encoded);
    }

    @Test
    void a200DocumentRoundTrips() {
        assertEquals(
                GraphSpec.json().decodeFromString(DOCUMENT), GraphSpec.json().decodeFromString(encode(Version.V2_0)));
    }

    @Test
    void migratesDownTo120() {
        var encoded = encode(Version.V1_2);
        assertTrue(encoded.contains("/1.2.0/schema.json"));
        assertEquals(
                GraphSpec.json().decodeFromString(DOCUMENT), GraphSpec.json().decodeFromString(encoded));
    }

    private static String doc(String nodeType, String relType, String suggested, String supported) {
        return """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "person": { "properties": { "ids": { "type": "%s" } } } },
                  "relationships": { "knows": { "type": "KNOWS", "from": { "node": "person" }, "to": { "node": "person" }, "properties": { "ids": { "type": "%s" } } } },
                  "extensions": {
                    "data_source_tables": {
                      "t": { "source": "s", "columns": [ { "name": "c", "suggested": "%s", "supported": [%s] } ] }
                    }
                  }
                }
                """.formatted(nodeType, relType, suggested, supported);
    }

    private static void assertMapped(String uuidDoc, String stringDoc, String version) {
        var spec = GraphSpec.json();
        var encoded = spec.encodeToString(spec.decodeFromString(uuidDoc), Type.GRAPH_SPEC, version);
        assertTrue(!encoded.contains("LIST<UUID>"));
        assertEquals(spec.decodeFromString(stringDoc), spec.decodeFromString(encoded));
    }

    @Test
    void mapsListUuidToListStringInEachLocation() {
        for (String version : new String[] {Version.V2_0, Version.V1_2}) {
            assertMapped(
                    doc("LIST<UUID>", "STRING", "STRING", "\"STRING\""),
                    doc("LIST<STRING>", "STRING", "STRING", "\"STRING\""),
                    version);
            assertMapped(
                    doc("STRING", "LIST<UUID>", "STRING", "\"STRING\""),
                    doc("STRING", "LIST<STRING>", "STRING", "\"STRING\""),
                    version);
            assertMapped(
                    doc("STRING", "STRING", "LIST<UUID>", "\"STRING\""),
                    doc("STRING", "STRING", "LIST<STRING>", "\"STRING\""),
                    version);
            assertMapped(
                    doc("STRING", "STRING", "STRING", "\"STRING\", \"LIST<UUID>\""),
                    doc("STRING", "STRING", "STRING", "\"STRING\", \"LIST<STRING>\""),
                    version);
        }
    }

    @Test
    void dedupesSupportedAfterMapping() {
        for (String version : new String[] {Version.V2_0, Version.V1_2}) {
            assertMapped(
                    doc("STRING", "STRING", "STRING", "\"LIST<UUID>\", \"LIST<STRING>\""),
                    doc("STRING", "STRING", "STRING", "\"LIST<STRING>\""),
                    version);
        }
    }

    @Test
    void listUuidRoundTripsAt300() {
        var document = doc("LIST<UUID>", "LIST<UUID>", "LIST<UUID>", "\"LIST<UUID>\"");
        var model = GraphSpec.json().decodeFromString(document);
        var encoded = GraphSpec.json().encodeToString(model);
        assertTrue(encoded.contains("LIST<UUID>"));
        assertEquals(model, GraphSpec.json().decodeFromString(encoded));
    }

    @Test
    void documentsWithoutListUuidStillRestamp() {
        var document = doc("UUID", "STRING", "UUID", "\"UUID\"");
        var model = GraphSpec.json().decodeFromString(document);
        var encoded = GraphSpec.json().encodeToString(model, Type.GRAPH_SPEC, Version.V2_0);
        assertTrue(encoded.contains("/2.0.0/schema.json"));
        assertEquals(model, GraphSpec.json().decodeFromString(encoded));
    }
}
