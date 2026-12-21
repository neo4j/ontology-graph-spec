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
package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.codec.format.JsonFormat
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.model.Version
import kotlin.test.Test
import kotlin.test.assertEquals

class OwnerPrefixedDataModelIdsTest {

    private val gsToDm3 = GraphSpecDataModelV3Migration()
    private val dm3ToGs = DataModelV3GraphSpecMigration()

    private fun graphSpec(nodes: String, relationships: String = "") = JsonFormat.default.decodeFromString(
        """{"schema": "${Version.schemaUrl(Version.LATEST)}", "version": "1.0.0", "id": "g",
            "nodes": {$nodes}, "relationships": {$relationships}}"""
    ) as SchemaMap

    private fun nodeWithIndex(id: String) = """
        "$id": {"labels": {"identifier": "$id"},
            "properties": {"p_$id": {"type": "STRING"}},
            "extensions": {"indexes": {"title": {"type": "RANGE", "labels": ["$id"], "properties": ["p_$id"],
                "name": "title_$id"}}}}"""

    private fun graphSchema(dm3: SchemaMap) = dm3.map("graphSchemaRepresentation").map("graphSchema")

    private fun dm3IndexIds(dm3: SchemaMap) = graphSchema(dm3).listOfMaps("indexes").map { it.string("\$id") }

    private fun dm3PropertyIds(dm3: SchemaMap): List<String> {
        val labels = graphSchema(dm3).listOfMaps("nodeLabels")
        val types = graphSchema(dm3).listOfMaps("relationshipTypes")
        return (labels + types).flatMap { owner ->
            owner.listOfMapsOrNull("properties").orEmpty().map { it.string("\$id") }
        }
    }

    @Test
    fun `index keys shared by two nodes get owner prefixed dm3 ids and round trip back to their keys`() {
        val gsInput = graphSpec("${nodeWithIndex("Document")}, ${nodeWithIndex("Chunk")}")

        val dm3 = gsToDm3.migrate(gsInput)
        val gsOutput = dm3ToGs.migrate(dm3)

        assertEquals(
            listOf("node:Document/title", "node:Chunk/title"),
            dm3IndexIds(dm3),
            "dm3 index ids must be unique"
        )
        for (node in listOf("Document", "Chunk")) {
            val index = gsOutput.map("nodes").map(node).map("extensions").map("indexes").map("title")
            assertEquals("title_$node", index.string("name"), "$node lost its own index")
        }
    }

    @Test
    fun `a node and a relationship with the same id and index key get different dm3 ids`() {
        val gsInput = graphSpec(
            nodeWithIndex("X"),
            """"X": {"type": "LINKS", "from": {"node": "X"}, "to": {"node": "X"},
                "properties": {"r": {"type": "STRING"}},
                "extensions": {"indexes": {"title": {"type": "RANGE", "properties": ["r"], "name": "title_rel"}}}}"""
        )

        val dm3 = gsToDm3.migrate(gsInput)

        assertEquals(
            setOf("node:X/title", "relationship:X/title"),
            dm3IndexIds(dm3).toSet(),
            "dm3 index ids must be unique"
        )
    }

    @Test
    fun `index keys used by only one owner keep their plain dm3 id`() {
        val dm3 = gsToDm3.migrate(graphSpec(nodeWithIndex("Document")))

        assertEquals(listOf("title"), dm3IndexIds(dm3))
    }

    @Test
    fun `shared property ids are used by every reference`() {
        val gsInput = JsonFormat.default.decodeFromString(
            """{"schema": "${Version.schemaUrl(Version.LATEST)}",
                "version": "1.0.0", "id": "g",
                "nodes": {
                    "Document": {"labels": {"identifier": "Document"},
                        "properties": {"id": {"type": "STRING"}},
                        "constraints": {"pk": {"type": "KEY", "properties": ["id"]}},
                        "extensions": {"indexes": {"idx": {"type": "RANGE", "labels": ["Document"], "properties": ["id"]}}}},
                    "Chunk": {"labels": {"identifier": "Chunk"},
                        "properties": {"id": {"type": "STRING"}}}
                },
                "relationships": {
                    "R": {"type": "LINKS", "from": {"node": "Document"}, "to": {"node": "Chunk"},
                        "properties": {"id": {"type": "STRING"}},
                        "constraints": {"rk": {"type": "KEY", "properties": ["id"]}},
                        "extensions": {"indexes": {"ridx": {"type": "RANGE", "properties": ["id"]}}}}
                },
                "extensions": {"data_source_mappings": {"load": [
                    {"type": "NODE", "node": "Document", "table": "docs",
                        "properties": {"id": {"column": "doc_id"}}, "identifying_properties": ["id"]},
                    {"type": "NODE", "node": "Chunk", "table": "chunks",
                        "properties": {"id": {"column": "chunk_id"}}, "identifying_properties": ["id"]},
                    {"type": "RELATIONSHIP", "relationship": "R", "table": "rels",
                        "properties": {"id": {"column": "rel_id"}}, "identifying_properties": ["id"],
                        "from_node_identifier": [{"node_property": "id", "relationship_column": "from_id"}],
                        "to_node_identifier": [{"node_property": "id", "relationship_column": "to_id"}]}
                ]}}}"""
        ) as SchemaMap

        val dm3 = gsToDm3.migrate(gsInput)
        val schema = graphSchema(dm3)
        fun refs(elements: List<SchemaMap>, entityType: String) = elements
            .first { it.string("entityType") == entityType }
            .listOfMaps("properties")
            .map { it.string("\$ref") }

        assertEquals(listOf("#nodeLabel:Document/id"), refs(schema.listOfMaps("constraints"), "node"))
        assertEquals(listOf("#relationshipType:R/id"), refs(schema.listOfMaps("constraints"), "relationship"))
        assertEquals(listOf("#nodeLabel:Document/id"), refs(schema.listOfMaps("indexes"), "node"))
        assertEquals(listOf("#relationshipType:R/id"), refs(schema.listOfMaps("indexes"), "relationship"))
        assertEquals(
            setOf("nodeLabel:Document/id", "nodeLabel:Chunk/id", "relationshipType:R/id"),
            dm3PropertyIds(dm3).toSet()
        )

        val extensions = dm3.map("graphSchemaExtensionsRepresentation")
        val nodeKeys = extensions.listOfMaps("nodeKeyProperties").associateBy {
            it.map("node").string("\$ref")
        }
        assertEquals(
            "#nodeLabel:Document/id",
            nodeKeys.getValue("#Document").listOfMaps("keyProperties")[0].string("\$ref")
        )
        assertEquals("#nodeLabel:Chunk/id", nodeKeys.getValue("#Chunk").listOfMaps("keyProperties")[0].string("\$ref"))
        val relationshipKeys = extensions.listOfMaps("relationshipKeyProperties").associateBy {
            it.map("relationship").string("\$ref")
        }
        assertEquals(
            "#relationshipType:R/id",
            relationshipKeys.getValue("#R").listOfMaps("keyProperties")[0].string("\$ref")
        )

        val mappings = dm3.map("graphMappingRepresentation")
        val nodeMappings = mappings.listOfMaps("nodeMappings").associateBy {
            it.map("node").string("\$ref")
        }
        assertEquals(
            "#nodeLabel:Document/id",
            nodeMappings.getValue("#Document").listOfMaps("propertyMappings")[0].map("property").string("\$ref")
        )
        val relationshipMapping = mappings.listOfMaps("relationshipMappings").single()
        assertEquals(
            "#relationshipType:R/id",
            relationshipMapping.listOfMaps("propertyMappings")[0].map("property").string("\$ref")
        )
        assertEquals(
            setOf("#nodeLabel:Document/id"),
            relationshipMapping.map("fromMappings").keys
        )
        assertEquals(
            setOf("#nodeLabel:Chunk/id"),
            relationshipMapping.map("toMappings").keys
        )

        val roundTrip = dm3ToGs.migrate(dm3)
        assertEquals(Version.schemaUrl(Version.LATEST), roundTrip.string("schema"))
        for ((group, id, key) in listOf(
            Triple("nodes", "Document", "pk"),
            Triple("relationships", "R", "rk")
        )) {
            val owner = roundTrip.map(group).map(id)
            assertEquals(setOf("id"), owner.map("properties").keys)
            assertEquals("id", owner.map("constraints").map(key).list("properties").single().toString())
        }
        val restoredMappings = roundTrip.map("extensions").map("data_source_mappings").listOfMaps("mapping0")
        for (mapping in restoredMappings) {
            assertEquals(setOf("id"), mapping.map("properties").keys)
            assertEquals("id", mapping.list("identifying_properties").single().toString())
        }
        val restoredRelationship = restoredMappings.single { "relationship" in it }
        for (end in listOf("from", "to")) {
            val identifier = restoredRelationship.listOfMaps("${end}_node_identifier").single()
            assertEquals("id", identifier.string("node_property"))
            assertEquals("${end}_id", identifier.string("relationship_column"))
        }
    }
}
