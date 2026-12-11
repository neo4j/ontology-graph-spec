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

class GraphSpecV30GraphSpecV20Test {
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
                        .replace("/3.0.0/", "/2.0.0/"),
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
}
