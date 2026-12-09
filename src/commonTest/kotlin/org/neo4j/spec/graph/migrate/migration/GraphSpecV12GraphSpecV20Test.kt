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
package org.neo4j.spec.graph.migrate.migration

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.model.extension.mapping.IdentifierMapping
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GraphSpecV12GraphSpecV20Test {

    private val input = """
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
    """.trimIndent()

    @Test
    fun `drops a property name that matches the id`() {
        val input = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": { "a": { "properties": { "id": { "type": "STRING", "name": "id" } } } }
            }
        """.trimIndent()

        val model = GraphSpec.Json.decodeFromString(input)

        assertTrue(model.nodes.getValue("a").properties.containsKey("id"))
    }

    @Test
    fun `rekeys a property by its name and updates every reference`() {
        val input = """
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
        """.trimIndent()

        val model = GraphSpec.Json.decodeFromString(input)

        val node = model.nodes.getValue("n")
        assertEquals(setOf("email", "id"), node.properties.keys)
        assertEquals(listOf("email"), node.constraints.getValue("c").properties)
        assertEquals(listOf("email"), node.extensions.indexes.getValue("i").properties)
        val relationship = model.relationships.getValue("r")
        assertEquals(setOf("since"), relationship.properties.keys)
        assertEquals(listOf("since"), relationship.constraints.getValue("rc").properties)

        val mappings = model.extensions.dataSourceMappings.getValue("load")
        val nodeMapping = mappings[0] as NodeMapping
        assertEquals(setOf("email", "id"), nodeMapping.properties.keys)
        assertEquals(listOf("id"), nodeMapping.identifyingProperties)
        val relationshipMapping = mappings[1] as RelationshipMapping
        assertEquals(setOf("since"), relationshipMapping.properties.keys)
        assertEquals(
            listOf(IdentifierMapping(nodeProperty = "id", relationshipColumn = "from_id")),
            relationshipMapping.fromNodeIdentifier
        )
        assertEquals(
            listOf(IdentifierMapping(nodeProperty = "id", relationshipColumn = "to_id")),
            relationshipMapping.toNodeIdentifier
        )
    }

    @Test
    fun `a blank name keeps the property id`() {
        val input = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": { "a": { "properties": { "id": { "type": "STRING", "name": "  " } } } }
            }
        """.trimIndent()

        val model = GraphSpec.Json.decodeFromString(input)

        assertTrue(model.nodes.getValue("a").properties.containsKey("id"))
    }

    @Test
    fun `rejects property names that collide`() {
        val input = """
            {
              "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
              "version": "1",
              "id": "test",
              "nodes": { "a": { "properties": {
                "a": { "type": "STRING", "name": "b" },
                "b": { "type": "STRING" }
              } } }
            }
        """.trimIndent()

        assertFailsWith<IllegalArgumentException> { GraphSpec.Json.decodeFromString(input) }
    }

    @Test
    fun `key moves to identifying properties`() {
        val mappings = GraphSpec.Json.decodeFromString(input).extensions.dataSourceMappings.getValue("load")
        val node = mappings[0] as NodeMapping
        assertEquals(listOf("id"), node.identifyingProperties)
        val relationship = mappings[1] as RelationshipMapping
        assertTrue(relationship.identifyingProperties.isEmpty())
    }

    @Test
    fun `target mappings move to node identifiers`() {
        val relationship =
            GraphSpec.Json.decodeFromString(
                input
            ).extensions.dataSourceMappings.getValue("load")[1] as RelationshipMapping
        assertEquals(
            listOf(IdentifierMapping(nodeProperty = "id", relationshipColumn = "from_id")),
            relationship.fromNodeIdentifier
        )
        assertEquals(
            listOf(IdentifierMapping(nodeProperty = "id", relationshipColumn = "to_id")),
            relationship.toNodeIdentifier
        )
    }
}
