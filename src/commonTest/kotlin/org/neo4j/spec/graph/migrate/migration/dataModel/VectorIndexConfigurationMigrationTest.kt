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
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.model.index.VectorIndexOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VectorIndexConfigurationMigrationTest {

    private val gsToDm3 = GraphSpecDataModelV3Migration()
    private val dm3ToGs = DataModelV3GraphSpecMigration()

    private fun propertySchema() = listOf(
        schemaMapOf(
            "\$id" to "p1",
            "token" to "embedding",
            "type" to schemaMapOf(
                "type" to "vector",
                "items" to schemaMapOf("type" to "float"),
                "dimension" to 768
            )
        )
    )

    private fun nodeLabelSchema() = schemaMapOf(
        "\$id" to "nl:0",
        "token" to "Document",
        "properties" to propertySchema()
    )

    private fun relationshipTypeSchema() = schemaMapOf(
        "\$id" to "rt:0",
        "token" to "LIKES",
        "properties" to propertySchema()
    )

    private fun nodeObjectSchema(id: String) = schemaMapOf(
        "\$id" to id,
        "labels" to listOf(mapOf("\$ref" to "#nl:0"))
    )

    private fun dm3Model(relationshipIndex: Boolean = false): SchemaMap {
        val index = mapOf(
            "\$id" to "i:0",
            "entityType" to (if (relationshipIndex) "relationship" else "node"),
            (if (relationshipIndex) "relationshipType" else "nodeLabel") to
                mapOf("\$ref" to (if (relationshipIndex) "#rt:0" else "#nl:0")),
            "indexType" to "vector",
            "properties" to listOf(mapOf("\$ref" to "#p1"))
        )
        return schemaMapOf(
            "version" to "3.0.0",
            "graphSchemaRepresentation" to schemaMapOf(
                "version" to "1.0.0",
                "graphSchema" to schemaMapOf(
                    "nodeLabels" to listOf(nodeLabelSchema()),
                    "relationshipTypes" to listOf(relationshipTypeSchema()),
                    "nodeObjectTypes" to (
                        if (relationshipIndex) {
                            listOf(
                                nodeObjectSchema("n:0"),
                                nodeObjectSchema("n:1")
                            )
                        } else {
                            listOf(nodeObjectSchema("n:0"))
                        }
                        ),
                    "relationshipObjectTypes" to (
                        if (relationshipIndex) {
                            listOf(
                                schemaMapOf(
                                    "\$id" to "r:0",
                                    "type" to mapOf("\$ref" to "#rt:0"),
                                    "from" to mapOf("\$ref" to "#n:0"),
                                    "to" to mapOf("\$ref" to "#n:1")
                                )
                            )
                        } else {
                            emptyList<Any>()
                        }
                        ),
                    "constraints" to emptyList<Any>(),
                    "indexes" to listOf(index)
                )
            ),
            "graphSchemaExtensionsRepresentation" to schemaMapOf(
                "vectorIndexConfigurations" to listOf(
                    schemaMapOf(
                        "index" to mapOf("\$ref" to "#i:0"),
                        "dimensions" to 768,
                        "similarityFunction" to "cosine",
                        "quantizationEnabled" to true,
                        "hnswM" to 16,
                        "hnswEfConstruction" to 200
                    )
                )
            ),
            "graphMappingRepresentation" to schemaMapOf(
                "dataSourceSchema" to schemaMapOf("type" to "local", "tableSchemas" to emptyList<Any>()),
                "nodeMappings" to emptyList<Any>(),
                "relationshipMappings" to emptyList<Any>()
            ),
            "configurations" to schemaMapOf("idsToIgnore" to emptyList<String>())
        )
    }

    @Test
    fun `each dm3 vector config key maps to one gs option name`() {
        val expected = mapOf(
            "dimensions" to "vector.dimensions",
            "similarityFunction" to "vector.similarity_function",
            "quantizationEnabled" to "vector.quantization.enabled",
            "hnswM" to "vector.hnsw.m",
            "hnswEfConstruction" to "vector.hnsw.ef_construction"
        )
        assertEquals(expected, graphSpecOptionByVectorIndexConfigKey, "key mapping changed")
    }

    @Test
    fun `node vector index config survives dm3 to gs to dm3`() {
        val roundTripped = dm3Model().let(dm3ToGs::migrate).let(gsToDm3::migrate)
        val config = assertSingleVectorConfig(roundTripped)
        assertConfigValues(config)

        val property = roundTripped.map("graphSchemaRepresentation").map("graphSchema")
            .listOfMaps("nodeLabels").first().listOfMaps("properties").first()
        val propertyType = assertNotNull(property.mapOrNull("type"), "property type lost")
        assertEquals(
            config.intOrNull("dimensions"),
            propertyType.intOrNull("dimension"),
            "index dimensions must equal property dimension"
        )
    }

    @Test
    fun `relationship vector index config survives dm3 to gs to dm3`() {
        val roundTripped = dm3Model(relationshipIndex = true).let(dm3ToGs::migrate).let(gsToDm3::migrate)
        val config = assertSingleVectorConfig(roundTripped)
        assertConfigValues(config)
    }

    @Test
    fun `dm3 to gs produces vector options that deserialize into VectorIndexOption`() {
        val gsModel = dm3ToGs.migrate(dm3Model())
        val decoded = JsonFormat.default.decodeFromSchema(gsModel)
        val index = assertNotNull(
            decoded.nodes["n:0"]?.extensions?.indexes?.values?.firstOrNull(),
            "vector index missing after deserialize"
        )
        val options = assertNotNull(index.options, "vector options missing after deserialize")
        assertTrue(
            options is VectorIndexOption,
            "got ${options::class.simpleName}, not VectorIndexOption, so type or key names are wrong"
        )
        with(options as VectorIndexOption) {
            assertEquals(768, dimensions, "dimensions missing from gs options")
            assertEquals("cosine", similarityFunction, "similarityFunction missing from gs options")
            assertEquals(true, quantizationEnabled, "quantizationEnabled missing from gs options")
            assertEquals(16, hnswM, "hnswM missing from gs options")
            assertEquals(200, hnswEfConstruction, "hnswEfConstruction missing from gs options")
        }
    }

    @Test
    fun `gs to dm3 moves vector options into vectorIndexConfigurations`() {
        val gsInput = dm3ToGs.migrate(dm3Model())
        val dm3Output = gsToDm3.migrate(gsInput)
        val config = assertSingleVectorConfig(dm3Output)
        assertConfigValues(config)
    }

    private fun assertSingleVectorConfig(dm3Output: SchemaMap) = assertNotNull(
        dm3Output.map("graphSchemaExtensionsRepresentation").listOfMapsOrNull("vectorIndexConfigurations"),
        "vectorIndexConfigurations missing from dm3 output"
    ).also { configs ->
        assertEquals(1, configs.size, "expected one vector index config")
    }.first()

    private fun assertConfigValues(config: SchemaMap) {
        assertEquals(
            "#i:0",
            assertNotNull(config.mapOrNull("index"), "index reference lost")?.get("\$ref").toString(),
            "config does not point to the vector index"
        )
        assertEquals(
            768,
            assertNotNull(config.intOrNull("dimensions"), "dimensions lost")
        )
        assertEquals(
            "cosine",
            assertNotNull(config.stringOrNull("similarityFunction"), "similarityFunction lost")
        )
        assertEquals(
            true,
            assertNotNull(config.boolOrNull("quantizationEnabled"), "quantizationEnabled lost")
        )
        assertEquals(16, config.intOrNull("hnswM"), "hnswM lost")
        assertEquals(200, config.intOrNull("hnswEfConstruction"), "hnswEfConstruction lost")
    }

    private fun graphSpecNodeWithVectorIndex(label: String, dimension: Int) = """
        "$label": {
            "labels": {"identifier": "$label"},
            "properties": {"p_$label": {"name": "embedding", "type": "VECTOR<FLOAT>", "dimension": $dimension}},
            "extensions": {"indexes": {"embedding": {
                "type": "VECTOR", "labels": ["$label"], "properties": ["p_$label"], "name": "embedding_$label",
                "options": {"type": "VECTOR", "vector.dimensions": $dimension}
            }}}
        }"""

    @Test
    fun `two owners with the same vector index key keep their own config through gs to dm3 to gs`() {
        val gsInput = JsonFormat.default.decodeFromString(
            """{"schema": "https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json", "version": "1.0.0", "id": "g",
                "nodes": {${graphSpecNodeWithVectorIndex(
                "Document",
                384
            )}, ${graphSpecNodeWithVectorIndex("Chunk", 768)}},
                "relationships": {}}"""
        ) as SchemaMap
        val dm3 = gsToDm3.migrate(gsInput)
        val indexIds = dm3.map("graphSchemaRepresentation").map("graphSchema").listOfMaps("indexes").map {
            it.string("\$id")
        }
        assertEquals(
            listOf("node:Document/embedding", "node:Chunk/embedding"),
            indexIds,
            "dm3 index ids must be unique"
        )
        val gsOutput = dm3ToGs.migrate(dm3)
        for ((node, dimension) in listOf("Document" to 384, "Chunk" to 768)) {
            val options = gsOutput.map(
                "nodes"
            ).map(node).map("extensions").map("indexes").map("embedding").map("options")
            assertEquals(dimension, options.intOrNull("vector.dimensions"), "$node lost its own vector dimensions")
        }
    }

    @Test
    fun `node and relationship with same id and index key keep their own config through gs to dm3 to gs`() {
        val gsInput = JsonFormat.default.decodeFromString(
            """{"schema": "https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json", "version": "1.0.0", "id": "g",
                "nodes": {
                    "X": {"labels": {"identifier": "X"},
                        "properties": {"p": {"name": "embedding", "type": "VECTOR<FLOAT>", "dimension": 384}},
                        "extensions": {"indexes": {"embedding": {"type": "VECTOR", "labels": ["X"], "properties": ["p"],
                            "name": "embedding_node", "options": {"type": "VECTOR", "vector.dimensions": 384}}}}}
                },
                "relationships": {
                    "X": {"type": "LINKS", "from": {"node": "X"}, "to": {"node": "X"},
                        "properties": {"p": {"name": "embedding", "type": "VECTOR<FLOAT>", "dimension": 768}},
                        "extensions": {"indexes": {"embedding": {"type": "VECTOR", "properties": ["p"],
                            "name": "embedding_relationship", "options": {"type": "VECTOR", "vector.dimensions": 768}}}}}
                }}"""
        ) as SchemaMap
        val gsOutput = dm3ToGs.migrate(gsToDm3.migrate(gsInput))
        for ((owners, dimension) in listOf("nodes" to 384, "relationships" to 768)) {
            val options = gsOutput.map(owners).map("X").map("extensions").map("indexes").map("embedding").map("options")
            assertEquals(dimension, options.intOrNull("vector.dimensions"), "$owners X lost its own vector dimensions")
        }
    }
}
