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
import kotlin.test.Test
import kotlin.test.assertEquals

class OwnerPrefixedDataModelIdsTest {

    private val gsToDm3 = GraphSpecDataModelV3Migration()
    private val dm3ToGs = DataModelV3GraphSpecMigration()

    private fun graphSpec(nodes: String, relationships: String = "") = JsonFormat.default.decodeFromString(
        """{"schema": "https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json", "version": "1.0.0", "id": "g",
            "nodes": {$nodes}, "relationships": {$relationships}}"""
    ) as SchemaMap

    private fun nodeWithIndex(id: String) = """
        "$id": {"labels": {"identifier": "$id"},
            "properties": {"p_$id": {"name": "title", "type": "STRING"}},
            "extensions": {"indexes": {"title": {"type": "RANGE", "labels": ["$id"], "properties": ["p_$id"],
                "name": "title_$id"}}}}"""

    private fun dm3IndexIds(dm3: SchemaMap) =
        dm3.map("graphSchemaRepresentation").map("graphSchema").listOfMaps("indexes").map { it.string("\$id") }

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
                "properties": {"r": {"name": "title", "type": "STRING"}},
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
}
