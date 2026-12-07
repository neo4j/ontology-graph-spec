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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;

@SuppressWarnings("deprecation")
class MappingIdentifierMigrationTest {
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
    void keyMovesToIdentifyingProperties() {
        var mappings = GraphSpec.json()
                .decodeFromString(INPUT)
                .getExtensions()
                .getDataSourceMappings()
                .get("load");
        var node = (NodeMapping) mappings.get(0);
        assertEquals(List.of("id"), node.getIdentifyingProperties());
        assertTrue(node.getKey().isEmpty());
        var relationship = (RelationshipMapping) mappings.get(1);
        assertTrue(relationship.getIdentifyingProperties().isEmpty());
        assertTrue(relationship.getKey().isEmpty());
    }

    @Test
    void deprecatedKeyIsKeptOnA120Document() {
        var model = GraphSpec.json().decodeFromString(INPUT.replace("1.2.0", "1.3.0"));
        var node = (NodeMapping)
                model.getExtensions().getDataSourceMappings().get("load").get(0);
        assertTrue(node.getIdentifyingProperties().isEmpty());
        assertEquals(List.of("id"), node.getKey());
    }

    @Test
    void targetMappingsMoveToIdentifiers() {
        var mappings = GraphSpec.json()
                .decodeFromString(INPUT)
                .getExtensions()
                .getDataSourceMappings()
                .get("load");
        var relationship = (RelationshipMapping) mappings.get(1);
        assertNull(relationship.getFromNode());
        assertNull(relationship.getToNode());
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

    @Test
    void deprecatedTargetMappingsAreKeptOnA130Document() {
        var model = GraphSpec.json().decodeFromString(INPUT.replace("1.2.0", "1.3.0"));
        var relationship = (RelationshipMapping)
                model.getExtensions().getDataSourceMappings().get("load").get(1);
        assertTrue(relationship.getFromNodeIdentifier().isEmpty());
        assertEquals("A", relationship.getFromNode().getLabel());
    }
}
