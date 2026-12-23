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

import java.util.List;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;

class GraphSpecV1_2GraphSpecV2_0Test {
    private static final String INPUT = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": { "a": { "properties": { "id": { "type": "STRING" } } } },
              "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
              "extensions": {
                "data_source_mappings": {
                  "load": [
                    { "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id" } }, "key": ["id"] },
                    {
                      "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
                      "from_node": { "label": "A", "properties": { "id": { "column": "from_id" } } },
                      "to_node": { "properties": { "id": { "column": "to_id" } } },
                      "key": []
                    },
                    { "type": "QUERY", "table": "t", "query": "RETURN 1" }
                  ]
                }
              }
            }
            """;

    @Test
    void dropsPropertyNameThatMatchesTheId() {
        var input = """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": { "id": { "type": "STRING", "name": "id" } } } }
                }
                """;
        var model = GraphSpec.json().decodeFromString(input);
        assertTrue(model.getNodes().get("a").getProperties().containsKey("id"));
    }

    @Test
    void rekeysPropertyByItsNameAndUpdatesEveryReference() {
        var input = """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": {
                    "n": {
                      "labels": { "identifier": "Person" },
                      "properties": {
                        "p0": { "type": "STRING", "name": "email" },
                        "id": { "type": "INTEGER", "name": "id" }
                      },
                      "constraints": { "c": { "type": "UNIQUE", "properties": ["p0"] } },
                      "extensions": {
                        "indexes": { "i": { "type": "RANGE", "labels": ["Person"], "properties": ["p0"] } }
                      }
                    }
                  },
                  "relationships": {
                    "r": {
                      "type": "KNOWS",
                      "from": { "node": "n" },
                      "to": { "node": "n" },
                      "properties": { "r0": { "type": "DATE", "name": "since" } },
                      "constraints": { "rc": { "type": "EXISTS", "properties": ["r0"] } }
                    }
                  },
                  "extensions": {
                    "data_source_mappings": {
                      "load": [
                        {
                          "type": "NODE", "node": "n", "table": "t",
                          "properties": { "p0": { "column": "email" }, "id": { "column": "id" } },
                          "key": ["id"]
                        },
                        {
                          "type": "RELATIONSHIP", "relationship": "r", "table": "rt",
                          "properties": { "r0": { "column": "since" } },
                          "from_node": { "properties": { "id": { "column": "from_id" } } },
                          "to_node": { "properties": { "id": { "column": "to_id" } } }
                        }
                      ]
                    }
                  }
                }
                """;

        var model = GraphSpec.json().decodeFromString(input);

        var node = model.getNodes().get("n");
        assertEquals(List.of("email", "id"), List.copyOf(node.getProperties().keySet()));
        assertEquals(List.of("email"), node.getConstraints().get("c").getProperties());
        assertEquals(
                List.of("email"), node.getExtensions().getIndexes().get("i").getProperties());
        var relationship = model.getRelationships().get("r");
        assertEquals(List.of("since"), List.copyOf(relationship.getProperties().keySet()));
        assertEquals(List.of("since"), relationship.getConstraints().get("rc").getProperties());

        var mappings = model.getExtensions().getDataSourceMappings().get("load");
        var nodeMapping = (NodeMapping) mappings.get(0);
        assertEquals(
                List.of("email", "id"), List.copyOf(nodeMapping.getProperties().keySet()));
        assertEquals(List.of("id"), nodeMapping.getIdentifyingProperties());
        var relationshipMapping = (RelationshipMapping) mappings.get(1);
        assertEquals(
                List.of("since"),
                List.copyOf(relationshipMapping.getProperties().keySet()));
        assertEquals(
                List.of(IdentifierMapping.builder("from_id").nodeProperty("id").build()),
                relationshipMapping.getFromNodeIdentifier());
        assertEquals(
                List.of(IdentifierMapping.builder("to_id").nodeProperty("id").build()),
                relationshipMapping.getToNodeIdentifier());
    }

    @Test
    void aBlankNameKeepsThePropertyId() {
        var input = """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": { "id": { "type": "STRING", "name": "  " } } } }
                }
                """;
        var model = GraphSpec.json().decodeFromString(input);
        assertTrue(model.getNodes().get("a").getProperties().containsKey("id"));
    }

    @Test
    void rejectsPropertyNamesThatCollide() {
        var input = """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": {
                    "a": { "type": "STRING", "name": "b" },
                    "b": { "type": "STRING" }
                  } } }
                }
                """;
        assertThrows(IllegalArgumentException.class, () -> GraphSpec.json().decodeFromString(input));
    }

    @Test
    void keyMovesToIdentifyingProperties() {
        var mappings = GraphSpec.json()
                .decodeFromString(INPUT)
                .getExtensions()
                .getDataSourceMappings()
                .get("load");
        var node = (NodeMapping) mappings.get(0);
        assertEquals(List.of("id"), node.getIdentifyingProperties());
        var relationship = (RelationshipMapping) mappings.get(1);
        assertTrue(relationship.getIdentifyingProperties().isEmpty());
    }

    @Test
    void targetMappingsMoveToIdentifiers() {
        var mappings = GraphSpec.json()
                .decodeFromString(INPUT)
                .getExtensions()
                .getDataSourceMappings()
                .get("load");
        var relationship = (RelationshipMapping) mappings.get(1);
        assertEquals(
                List.of(IdentifierMapping.builder("from_id").nodeProperty("id").build()),
                relationship.getFromNodeIdentifier());
        assertEquals(
                List.of(IdentifierMapping.builder("to_id").nodeProperty("id").build()),
                relationship.getToNodeIdentifier());
    }

    @Test
    void identifiersRoundTrip() {
        var model = GraphSpec.json().decodeFromString(INPUT);
        var encoded = GraphSpec.json().encodeToString(model);
        assertTrue(encoded.contains("\"from_node_identifier\""));
        assertFalse(encoded.contains("\"from_node\""));
        assertEquals(model, GraphSpec.json().decodeFromString(encoded));
    }
}
