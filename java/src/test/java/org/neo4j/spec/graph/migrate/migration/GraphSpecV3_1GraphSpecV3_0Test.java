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

class GraphSpecV3_1GraphSpecV3_0Test {
    private static final int LEGACY = 1024;

    private static String document(String description) {
        return """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "description": "%s",
                  "nodes": {
                    "n": {
                      "labels": { "identifier": "N" },
                      "description": "%s",
                      "properties": { "p": { "type": "STRING", "description": "%s" } },
                      "extensions": {
                        "tools": {
                          "node_tool": {
                            "type": "CANONICAL_READ_QUERY", "name": "Node tool",
                            "description": "%s", "query": "RETURN 1"
                          }
                        }
                      }
                    }
                  },
                  "relationships": {
                    "r": {
                      "type": "R", "from": { "node": "n" }, "to": { "node": "n" },
                      "description": "%s",
                      "properties": { "p": { "type": "STRING", "description": "%s" } },
                      "extensions": {
                        "tools": {
                          "rel_tool": {
                            "type": "CANONICAL_READ_QUERY", "name": "Rel tool",
                            "description": "%s", "query": "RETURN 1"
                          }
                        }
                      }
                    }
                  },
                  "extensions": {
                    "tools": {
                      "root_tool": {
                        "type": "CANONICAL_READ_QUERY", "name": "Root tool",
                        "description": "%s", "query": "RETURN 1"
                      }
                    }
                  }
                }
                """.formatted(
                description, description, description, description, description, description, description, description);
    }

    @Test
    void downgradeTruncatesNestedDescriptionsButNotTheModelDescription() {
        var input = document("a".repeat(LEGACY + 1));
        var model = GraphSpec.json().decodeFromString(input);
        var downgraded = GraphSpec.json().encodeToString(model, Type.GRAPH_SPEC, Version.V3_0);
        var result = GraphSpec.json().decodeFromString(downgraded);
        var expected = "a".repeat(LEGACY);

        assertTrue(downgraded.contains(Version.schemaUrl(Version.V3_0)));
        assertEquals(Version.schemaUrl(Version.LATEST), result.getSchema());
        assertEquals("a".repeat(LEGACY + 1), result.getDescription());
        assertEquals(expected, result.getNodes().get("n").getDescription());
        assertEquals(
                expected, result.getNodes().get("n").getProperties().get("p").getDescription());
        assertEquals(
                expected,
                result.getNodes()
                        .get("n")
                        .getExtensions()
                        .getTools()
                        .get("node_tool")
                        .getDescription());
        assertEquals(expected, result.getRelationships().get("r").getDescription());
        assertEquals(
                expected,
                result.getRelationships().get("r").getProperties().get("p").getDescription());
        assertEquals(
                expected,
                result.getRelationships()
                        .get("r")
                        .getExtensions()
                        .getTools()
                        .get("rel_tool")
                        .getDescription());
        assertEquals(
                expected, result.getExtensions().getTools().get("root_tool").getDescription());
    }

    @Test
    void downgradeTruncatesByCodePoint() {
        var emoji = "\uD83D\uDE00".repeat(LEGACY + 1);
        var downgraded = GraphSpec.json()
                .encodeToString(GraphSpec.json().decodeFromString(document(emoji)), Type.GRAPH_SPEC, Version.V3_0);
        var description = GraphSpec.json()
                .decodeFromString(downgraded)
                .getNodes()
                .get("n")
                .getDescription();

        assertEquals(LEGACY, description.codePointCount(0, description.length()));
        assertEquals("\uD83D\uDE00".repeat(LEGACY), description);
    }

    @Test
    void upgradingFrom3_0StampsTheLatestVersion() {
        var model = GraphSpec.json().decodeFromString(document("a".repeat(LEGACY)));
        var asV30 = GraphSpec.json().encodeToString(model, Type.GRAPH_SPEC, Version.V3_0);
        var upgraded = GraphSpec.json().decodeFromString(asV30);

        assertEquals(Version.schemaUrl(Version.LATEST), upgraded.getSchema());
        assertEquals("a".repeat(LEGACY), upgraded.getNodes().get("n").getDescription());
    }
}
