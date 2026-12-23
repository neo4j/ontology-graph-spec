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

import org.neo4j.spec.graph.codec.schema.SchemaLiteral
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.SchemaNull
import org.neo4j.spec.graph.codec.schema.schemaListOf
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.model.Version
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GraphSpecDataModelV3MigrationTest {

    private val migration = GraphSpecDataModelV3Migration()

    @Test
    fun `export rejects column identification with a data model error`() {
        val nodeMapping = schemaMapOf("node" to "a", "table" to "nodes", "identifying_columns" to listOf("id"))
        val relationshipMapping = schemaMapOf(
            "relationship" to "r",
            "table" to "edges",
            "from_node_identifier" to listOf(schemaMapOf("node_column" to "id", "relationship_column" to "from_id"))
        )
        for (mapping in listOf(nodeMapping, relationshipMapping)) {
            val input = schemaMapOf(
                "relationships" to schemaMapOf(
                    "r" to schemaMapOf(
                        "type" to "LINKS",
                        "from" to schemaMapOf("node" to "a"),
                        "to" to schemaMapOf("node" to "a")
                    )
                ),
                "extensions" to schemaMapOf("data_source_mappings" to mapOf("load" to listOf(mapping)))
            )
            val error = assertFailsWith<IllegalArgumentException> { migration.migrate(input) }
            assertTrue(error.message.orEmpty().contains("Data Model 3.0.0 doesn't support"))
        }
    }

    @Test
    fun `export rejects tools with their path`() {
        val input = schemaMapOf("extensions" to schemaMapOf("tools" to mapOf("lookup" to schemaMapOf())))

        val error = assertFailsWith<IllegalArgumentException> { migration.migrate(input) }

        assertTrue(
            error.message.orEmpty().contains("Tool /extensions/tools/lookup can't be expressed in Data Model 3.0.0")
        )
    }

    @Test
    fun `migrate converts node labels and properties correctly`() {
        val input = schemaMapOf(
            "version" to "2.0",
            "nodes" to schemaMapOf(
                "node1" to schemaMapOf(
                    "labels" to schemaMapOf(
                        "identifier" to "Person",
                        "implied" to listOf("Entity")
                    ),
                    "properties" to schemaMapOf(
                        "p1" to schemaMapOf(
                            "type" to "STRING",
                            "mustExist" to true,
                            "description" to "prop description"
                        )
                    ),
                    "description" to "a description"
                )
            )
        )

        val result = migration.migrate(input)

        // Verify Node Labels
        val nodeLabels = result
            .map("graphSchemaRepresentation")
            .map("graphSchema")
            .listOfMaps("nodeLabels")
        assertEquals(2, nodeLabels.size)
        val personLabel = nodeLabels.first { it.string("token") == "Person" }
        assertEquals("nl:0", personLabel.string("\$id"))

        // Verify Properties moved to Label
        val props = personLabel.listOfMaps("properties")
        assertEquals("p1", props[0].string("\$id"))
        assertEquals("p1", props[0].string("token"))
        assertEquals("string", props[0].map("type").string("type"))
        assertEquals("prop description", props[0].string("description"))

        // Verify Object Type
        val nodeObjectTypes = result
            .map("graphSchemaRepresentation")
            .map("graphSchema")
            .listOfMaps("nodeObjectTypes")
        assertEquals("node1", nodeObjectTypes[0].string("\$id"))
        assertEquals("a description", nodeObjectTypes[0].string("description"))
        val labelRefs = nodeObjectTypes[0].listOfMaps("labels")
        assertEquals("#nl:0", labelRefs[0].string("\$ref"))
    }

    @Test
    fun `migrate deduplicates properties when multiple nodes share the same primary label`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING"))
                ),
                "n2" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING"))
                )
            )
        )

        val result = migration.migrate(input)
        val nodeLabels = result
            .map("graphSchemaRepresentation")
            .map("graphSchema")
            .listOfMaps("nodeLabels")

        // The logic creates a new ID nl:0, nl:1 for every label found in the loop.
        // However, the test verifies if the properties list for a specific label ID remains unique.
        val personLabel = nodeLabels.first { it.string("token") == "Person" }
        val props = personLabel.listOfMaps("properties")
        assertEquals(1, props.size, "Property p1 should not be duplicated in the label definition")
    }

    @Test
    fun `migrate converts relationships and handles ObjectType references`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf("n1" to schemaMapOf("labels" to schemaMapOf("identifier" to "A"))),
            "relationships" to schemaMapOf(
                "rel1" to schemaMapOf(
                    "type" to "WORKS_AT",
                    "from" to schemaMapOf("node" to "n1"),
                    "to" to schemaMapOf("node" to "n2"),
                    "properties" to schemaMapOf(
                        "since" to schemaMapOf(
                            "type" to "INTEGER",
                            "description" to "prop description"
                        )
                    ),
                    "description" to "a description"
                )
            )
        )

        val result = migration.migrate(input)
        val schema = result.map("graphSchemaRepresentation").map("graphSchema")

        // Verify Relationship Type
        val relTypes = schema.listOfMaps("relationshipTypes")
        assertEquals("rt:0", relTypes[0].string("\$id"))
        assertEquals("prop description", relTypes[0].listOfMaps("properties")[0].string("description"))

        // Verify Relationship Object Type (the link between nodes)
        val relObjectTypes = schema.listOfMaps("relationshipObjectTypes")
        assertEquals("rel1", relObjectTypes[0].string("\$id"))
        assertEquals("a description", relObjectTypes[0].string("description"))
        assertEquals("#rt:0", relObjectTypes[0].map("type").string("\$ref"))
        assertEquals("#n1", relObjectTypes[0].map("from").string("\$ref"))
    }

    @Test
    fun `migrate handles relationship constraints and sets relationshipType ref`() {
        val input = schemaMapOf(
            "relationships" to schemaMapOf(
                "r:1" to schemaMapOf(
                    "type" to "LIVES_IN",
                    "from" to schemaMapOf("node" to "n1"),
                    "to" to schemaMapOf("node" to "n2"),
                    "constraints" to schemaMapOf(
                        "rel_uniq" to schemaMapOf("type" to "UNIQUE", "properties" to listOf("p1"))
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val constraints = result.map("graphSchemaRepresentation")
            .map("graphSchema").listOfMaps("constraints")

        val relConstraint = constraints[0]
        assertEquals("rel_uniq", relConstraint.string("\$id"))
        assertEquals("relationship", relConstraint.string("entityType"))
        assertEquals("#rt:0", relConstraint.map("relationshipType").string("\$ref"))
        // Ensure nodeLabel is omitted rather than null
        assertFalse(relConstraint.containsKey("nodeLabel"))
    }

    @Test
    fun `migrate handles constraints and indexes with type transformation`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "User"),
                    "constraints" to schemaMapOf(
                        "uniq_id" to schemaMapOf("type" to "UNIQUE", "properties" to listOf("p1"))
                    ),
                    "extensions" to schemaMapOf(
                        "indexes" to schemaMapOf(
                            "idx_name" to schemaMapOf("type" to "RANGE", "properties" to listOf("p2"))
                        )
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val graphSchema = result.map("graphSchemaRepresentation").map("graphSchema")

        val constraint = graphSchema.listOfMaps("constraints")[0]
        assertEquals("uniqueness", constraint.string("constraintType"))
        assertEquals("#nl:0", constraint.map("nodeLabel").string("\$ref"))
        assertFalse(constraint.containsKey("relationshipType"))

        val index = graphSchema.listOfMaps("indexes")[0]
        assertEquals("range", index.string("indexType"))
    }

    @Test
    fun `migrate maps each constraint and index type to its data model word`() {
        val constraintTypes = listOf("UNIQUE", "KEY", "EXISTS", "PROPERTY_TYPE")
        val indexTypes = listOf("RANGE", "TEXT", "FULLTEXT", "POINT", "VECTOR", "LOOKUP")
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "User"),
                    "constraints" to constraintTypes.associate { type ->
                        "c_$type" to schemaMapOf("type" to type, "properties" to listOf("p1"))
                    },
                    "extensions" to schemaMapOf(
                        "indexes" to indexTypes.associate { type ->
                            "i_$type" to schemaMapOf("type" to type, "properties" to listOf("p1"))
                        }
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val graphSchema = result.map("graphSchemaRepresentation").map("graphSchema")

        assertEquals(
            mapOf(
                "c_UNIQUE" to "uniqueness",
                "c_KEY" to "key",
                "c_EXISTS" to "propertyExistence",
                "c_PROPERTY_TYPE" to "propertyType"
            ),
            graphSchema.listOfMaps("constraints").associate { it.string("\$id") to it.string("constraintType") }
        )
        assertEquals(
            mapOf(
                "i_RANGE" to "range",
                "i_TEXT" to "text",
                "i_FULLTEXT" to "fullText",
                "i_POINT" to "point",
                "i_VECTOR" to "vector",
                "i_LOOKUP" to "lookup"
            ),
            graphSchema.listOfMaps("indexes").associate { it.string("\$id") to it.string("indexType") }
        )
        assertEquals(
            "p1_User_type",
            graphSchema.listOfMaps("constraints").first { it.string("\$id") == "c_PROPERTY_TYPE" }.string("name")
        )
    }

    @Test
    fun `convertGraphMapping correctly recovers relationship IDs via findRelationshipId`() {
        val input = schemaMapOf(
            "relationships" to schemaMapOf(
                "actual_rel_id" to schemaMapOf(
                    "type" to "FOLLOWS",
                    "from" to schemaMapOf("node" to "User"),
                    "to" to schemaMapOf("node" to "User")
                )
            ),
            "extensions" to schemaMapOf(
                "data_source_mappings" to schemaMapOf(
                    "m0" to listOf(
                        schemaMapOf(
                            "relationship" to "actual_rel_id",
                            "table" to "user_follows",
                            "from_node_identifier" to
                                listOf(schemaMapOf("node_property" to "uid", "relationship_column" to "from_id")),
                            "to_node_identifier" to
                                listOf(schemaMapOf("node_property" to "uid", "relationship_column" to "to_id"))
                        )
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val relMappings = result
            .map("graphMappingRepresentation")
            .listOfMaps("relationshipMappings")

        assertEquals(1, relMappings.size)
        // Verify that findRelationshipId matched "FOLLOWS" + "User" -> "User" to "actual_rel_id"
        assertEquals("#actual_rel_id", relMappings[0].map("relationship").string("\$ref"))
        assertEquals("user_follows", relMappings[0].string("tableName"))
        assertEquals("from_id", relMappings[0].map("fromMappings").string("#uid"))
        assertEquals("to_id", relMappings[0].map("toMappings").string("#uid"))
    }

    @Test
    fun `convertGraphMapping ignores relationship mappings that cannot be resolved`() {
        val input = schemaMapOf(
            "relationships" to schemaMapOf(), // Empty
            "extensions" to schemaMapOf(
                "data_source_mappings" to schemaMapOf(
                    "m0" to listOf(
                        schemaMapOf(
                            "relationship" to "NON_EXISTENT"
                        )
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val relMappings = result
            .map("graphMappingRepresentation")
            .listOfMapsOrNull("relationshipMappings")
        assertEquals(emptyList(), relMappings)
    }

    @Test
    fun `convertExtensions identifies key properties from mappings`() {
        val input = schemaMapOf(
            "extensions" to schemaMapOf(
                "data_source_mappings" to schemaMapOf(
                    "m0" to listOf(
                        schemaMapOf(
                            "node" to "node1",
                            "table" to "table1",
                            "properties" to schemaMapOf(
                                "p1" to schemaMapOf("field" to "field1"),
                                "p2" to schemaMapOf("field" to "field2"),
                                "p3" to schemaMapOf("field" to "field3")
                            ),
                            "identifying_properties" to schemaListOf("p1")
                        ),
                        schemaMapOf(
                            "relationship" to "relationship1",
                            "table" to "table2",
                            "properties" to schemaMapOf(
                                "p1" to schemaMapOf("field" to "field1"),
                                "p2" to schemaMapOf("field" to "field2"),
                                "p3" to schemaMapOf("field" to "field3")
                            ),
                            "identifying_properties" to schemaListOf("p2", "p3")
                        )
                    )
                )
            )
        )

        val result = migration.convertExtensions(input, vectorIndexConfigurations = emptyList())
        assertNotNull(result)

        val nodeKeyProps = result.listOfMaps("nodeKeyProperties")
        assertEquals(1, nodeKeyProps.size)
        assertEquals("#node1", nodeKeyProps[0].map("node").string("\$ref"))
        val nodeKeys = nodeKeyProps[0].listOfMaps("keyProperties")
        assertEquals(1, nodeKeys.size)
        assertEquals("#p1", nodeKeys[0].string("\$ref"))

        val relationshipKeyProps = result.listOfMaps("relationshipKeyProperties")
        assertEquals(1, relationshipKeyProps.size)
        assertEquals("#relationship1", relationshipKeyProps[0].map("relationship").string("\$ref"))
        val relKeys = relationshipKeyProps[0].listOfMaps("keyProperties")
        assertEquals(2, relKeys.size)
        assertEquals("#p2", relKeys[0].string("\$ref"))
    }

    @Test
    fun `convertSourceSchema handles complex foreign keys correctly`() {
        val input = schemaMapOf(
            "extensions" to schemaMapOf(
                "data_source_tables" to schemaMapOf(
                    "Orders" to schemaMapOf(
                        "source" to "SQL",
                        "foreign_keys" to schemaMapOf(
                            "fk_customer" to schemaMapOf(
                                "columns" to listOf("cust_id", "region_id"),
                                "references" to schemaMapOf(
                                    "table" to "Customers",
                                    "columns" to listOf("id", "reg_id")
                                )
                            )
                        )
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val tableSchemas = result
            .map("graphMappingRepresentation")
            .map("dataSourceSchema")
            .listOfMaps("tableSchemas")

        val fk = tableSchemas[0].listOfMaps("foreignKeys")[0]
        assertEquals("Customers", fk.string("referencedTable"))

        val fields = fk.listOfMaps("fields")
        assertEquals(2, fields.size)
        assertEquals("cust_id", fields[0].string("field"))
        assertEquals("id", fields[0].string("referencedField"))
        assertEquals("region_id", fields[1].string("field"))
        assertEquals("reg_id", fields[1].string("referencedField"))
    }

    @Test
    fun `convertFields transforms raw types to camelCase recommended types`() {
        val fieldsInput = listOf(
            schemaMapOf(
                "name" to "first_name",
                "suggested" to "STRING",
                "supported" to listOf(SchemaLiteral("STRING"), SchemaLiteral("INTEGER"))
            )
        )

        val fields = migration.convertFields(fieldsInput)

        assertEquals("first_name", fields[0].string("name"))
        assertEquals("string", fields[0].map("recommendedType").string("type"))
        val supported = fields[0].listOfMaps("supportedTypes")
        assertEquals("string", supported[0].string("type"))
        assertEquals("integer", supported[1].string("type"))
    }

    @Test
    fun `convertFields restores sample data from custom extensions`() {
        val fieldsInput = listOf(
            schemaMapOf("name" to "categoryID", "custom" to schemaMapOf("sample" to "1")),
            schemaMapOf("name" to "description")
        )

        val fields = migration.convertFields(fieldsInput)

        assertEquals("1", fields[0].string("sample"))
        assertFalse(fields[1].containsKey("sample"))
    }

    @Test
    fun `convertFields writes dimension field for vector types`() {
        val fieldsInput = listOf(
            schemaMapOf(
                "name" to "embeddingWithDim",
                "suggested" to "VECTOR<FLOAT>",
                "supported" to listOf(SchemaLiteral("VECTOR<FLOAT>"), SchemaLiteral("VECTOR<FLOAT32>")),
                "dimension" to 123
            ),
            schemaMapOf(
                "name" to "embedding",
                "suggested" to "VECTOR<FLOAT>",
                "supported" to listOf(SchemaLiteral("VECTOR<FLOAT>"))
            ),
            schemaMapOf(
                "name" to "stringWithDim",
                "suggested" to "STRING",
                "supported" to listOf(SchemaLiteral("STRING")),
                "dimension" to 8
            )
        )

        val fields = migration.convertFields(fieldsInput)

        assertEquals(123, fields[0].map("recommendedType").intOrNull("dimension"))
        assertEquals(
            listOf(123, 123),
            fields[0].listOfMaps("supportedTypes").map { it.intOrNull("dimension") }
        )

        assertFalse(fields[1].map("recommendedType").containsKey("dimension"))
        assertFalse(fields[2].map("recommendedType").containsKey("dimension"))
    }

    @Test
    fun `convertProperties writes dimension field for vector types`() {
        val properties = mapOf(
            "p1" to schemaMapOf("token" to "embeddingWithDim", "type" to "VECTOR<FLOAT>", "dimension" to 123),
            "p2" to schemaMapOf("token" to "embedding", "type" to "VECTOR<FLOAT>"),
            "p3" to schemaMapOf("token" to "stringWithDim", "type" to "LIST<STRING>", "dimension" to 4)
        )

        val converted = migration.convertProperties(properties).associateBy { it.string("\$id") }

        val vector = converted["p1"]!!.map("type")
        assertEquals("vector", vector.string("type"))
        assertEquals(123, vector.intOrNull("dimension"))

        assertFalse(converted["p2"]!!.map("type").containsKey("dimension"))
        assertFalse(converted["p3"]!!.map("type").containsKey("dimension"))
    }

    @Test
    fun `convertProperties widens types the data model does not support`() {
        val properties = mapOf(
            "float32" to schemaMapOf("token" to "f32", "type" to "FLOAT32"),
            "integer8" to schemaMapOf("token" to "i8", "type" to "INTEGER8"),
            "integer16" to schemaMapOf("token" to "i16", "type" to "INTEGER16"),
            "integer32" to schemaMapOf("token" to "i32", "type" to "INTEGER32"),
            "listUuid" to schemaMapOf("token" to "luuid", "type" to "LIST<UUID>"),
            "listFloat32" to schemaMapOf("token" to "lf32", "type" to "LIST<FLOAT32>"),
            "listInteger8" to schemaMapOf("token" to "li8", "type" to "LIST<INTEGER8>"),
            "listInteger16" to schemaMapOf("token" to "li16", "type" to "LIST<INTEGER16>"),
            "listInteger32" to schemaMapOf("token" to "li32", "type" to "LIST<INTEGER32>")
        )

        val converted = migration.convertProperties(properties).associateBy { it.string("\$id") }

        fun Map<String, SchemaMap>.scalarType(key: String) = getValue(key).map("type").string("type")
        fun Map<String, SchemaMap>.listType(key: String) = getValue(key).map("type").map("items").string("type")

        assertEquals("float", converted.scalarType("float32"))
        assertEquals("integer", converted.scalarType("integer8"))
        assertEquals("integer", converted.scalarType("integer16"))
        assertEquals("integer", converted.scalarType("integer32"))
        assertEquals("array", converted.getValue("listUuid").map("type").string("type"))
        assertEquals("string", converted.listType("listUuid"))
        assertEquals("float", converted.listType("listFloat32"))
        assertEquals("integer", converted.listType("listInteger8"))
        assertEquals("integer", converted.listType("listInteger16"))
        assertEquals("integer", converted.listType("listInteger32"))
    }

    @Test
    fun `convertProperties keeps ANY and UUID as data model standalone types`() {
        val properties = mapOf(
            "untyped" to schemaMapOf("token" to "untyped"),
            "any" to schemaMapOf("token" to "any", "type" to "ANY"),
            "uuid" to schemaMapOf("token" to "uuid", "type" to "UUID")
        )

        val converted = migration.convertProperties(properties).associateBy { it.string("\$id") }

        fun Map<String, SchemaMap>.scalarType(key: String) = getValue(key).map("type").string("type")

        assertEquals("any", converted.scalarType("untyped"))
        assertEquals("any", converted.scalarType("any"))
        assertEquals("uuid", converted.scalarType("uuid"))
    }

    @Test
    fun `convertProperties keeps vector element types the data model supports`() {
        val vectorTypes = listOf("VECTOR<FLOAT32>", "VECTOR<INTEGER8>", "VECTOR<INTEGER16>", "VECTOR<INTEGER32>")
        val properties = vectorTypes.associateWith { type ->
            schemaMapOf("token" to type, "type" to type, "dimension" to 4)
        }

        val converted = migration.convertProperties(properties).associateBy { it.string("\$id") }

        for (type in vectorTypes) {
            val itemType = type.removePrefix("VECTOR<").removeSuffix(">").lowercase()
            assertEquals(itemType, converted.getValue(type).map("type").map("items").string("type"))
        }
    }

    @Test
    fun `convertVisualisation transforms coordinates correctly`() {
        val schema = schemaMapOf(
            "nodes" to schemaMapOf(
                "node1" to schemaMapOf(
                    "extensions" to schemaMapOf("display" to schemaMapOf("x" to 100.23, "y" to 200.12))
                ),
                "node2" to schemaMapOf("labels" to schemaMapOf("identifier" to "NoDisplay"))
            )
        )

        val result = migration.convertVisualisation(schema)

        assertNotNull(result)
        val nodes = result.listOfMaps("nodes")
        assertEquals("node1", nodes[0].string("id"))
        assertEquals(100.23, nodes[0].map("position").string("x").toDouble())
        assertEquals(200.12, nodes[0].map("position").string("y").toDouble())
    }

    @Test
    fun `convertExtensions emits nodeKeyProperties as empty list when no node has key properties`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "properties" to schemaMapOf(
                        "p1" to schemaMapOf("mustExist" to false, "unique" to true), // mustExist — not a key
                        "p2" to schemaMapOf("mustExist" to true, "unique" to false) // not unique — not a key
                    )
                )
            ),
            "relationships" to schemaMapOf(
                "r1" to schemaMapOf(
                    "properties" to schemaMapOf(
                        "p1" to schemaMapOf("nullable" to true, "unique" to true), // nullable — not a key
                        "p2" to schemaMapOf("nullable" to false, "unique" to false) // not unique — not a key
                    )
                )
            )
        )

        val result = migration.convertExtensions(input, vectorIndexConfigurations = emptyList())

        assertNotNull(result)
        assertTrue(result.containsKey("nodeKeyProperties"), "nodeKeyProperties key must always be present")
        assertEquals(emptyList(), result.listOfMapsOrNull("nodeKeyProperties"))
        assertNull(result.listOfMapsOrNull("relationshipKeyProperties"))
    }

    @Test
    fun `migrate graphMappingRepresentation is complete when tables key is absent`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf("labels" to schemaMapOf("identifier" to "Person"))
            )
        )

        val result = migration.migrate(input)
        val mapping = result.map("graphMappingRepresentation")

        assertTrue(mapping.containsKey("dataSourceSchema"), "dataSourceSchema must always be present")
        val dataSourceSchema = mapping.map("dataSourceSchema")
        assertTrue(dataSourceSchema["type"] is SchemaNull, "type should be null when no tables")
        assertEquals(emptyList(), dataSourceSchema.listOfMapsOrNull("tableSchemas"))

        assertTrue(mapping.containsKey("nodeMappings"), "nodeMappings must always be present")
        assertEquals(emptyList(), mapping.listOfMapsOrNull("nodeMappings"))

        assertTrue(mapping.containsKey("relationshipMappings"), "relationshipMappings must always be present")
        assertEquals(emptyList(), mapping.listOfMapsOrNull("relationshipMappings"))
    }

    @Test
    fun `migrate graphMappingRepresentation is complete when tables key is present but empty`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf("labels" to schemaMapOf("identifier" to "Person"))
            ),
            "extensions" to schemaMapOf("data_source_tables" to schemaMapOf()) // key present, but no table entries
        )

        val result = migration.migrate(input)
        val mapping = result.map("graphMappingRepresentation")

        assertTrue(mapping.containsKey("dataSourceSchema"), "dataSourceSchema must be present even for empty tables")
        val dataSourceSchema = mapping.map("dataSourceSchema")
        assertTrue(dataSourceSchema.containsKey("tableSchemas"), "tableSchemas must be present even when empty")
        assertEquals(emptyList(), dataSourceSchema.listOfMapsOrNull("tableSchemas"))

        assertEquals(emptyList(), mapping.listOfMapsOrNull("nodeMappings"))
        assertEquals(emptyList(), mapping.listOfMapsOrNull("relationshipMappings"))
    }

    @Test
    fun `migrate always includes configurations with idsToIgnore`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf("labels" to schemaMapOf("identifier" to "Person"))
            )
        )

        val result = migration.migrate(input)
        val dataModel = result

        assertTrue(dataModel.containsKey("configurations"), "configurations must always be present")
        val configurations = dataModel.map("configurations")
        assertTrue(configurations.containsKey("idsToIgnore"), "idsToIgnore must always be present")
        assertEquals(0, configurations.listOrNull("idsToIgnore")?.content?.size)
    }

    @Test
    fun `migrate emits expanded true for each converted table schema`() {
        val input = schemaMapOf(
            "extensions" to schemaMapOf(
                "data_source_tables" to schemaMapOf(
                    "users" to schemaMapOf(
                        "source" to "local",
                        "fields" to schemaMapOf(
                            "id" to schemaMapOf("type" to "INTEGER")
                        )
                    )
                )
            )
        )

        val result = migration.migrate(input)
        val tableSchemas = result
            .map("graphMappingRepresentation")
            .map("dataSourceSchema")
            .listOfMaps("tableSchemas")

        assertEquals(1, tableSchemas.size)
        assertTrue(tableSchemas[0].containsKey("expanded"), "expanded must be present on each table schema")
        assertTrue(tableSchemas[0].bool("expanded"), "expanded should default to true")
    }

    @Test
    fun `migrate handles completely empty schema without crashing`() {
        val emptyInput = schemaMapOf("version" to "2.0")

        val result = migration.migrate(emptyInput)

        val graphSchema = result
            .map("graphSchemaRepresentation")
            .map("graphSchema")

        assertEquals(0, graphSchema.listOfMaps("nodeLabels").size)
        assertEquals(0, graphSchema.listOfMaps("relationshipTypes").size)
        assertEquals(0, graphSchema.listOfMaps("nodeObjectTypes").size)
        assertEquals(0, graphSchema.listOfMaps("relationshipObjectTypes").size)
        assertEquals(0, graphSchema.listOfMaps("constraints").size)
        assertEquals(0, graphSchema.listOfMaps("indexes").size)
    }

    @Test
    fun `migrate emits a flat data model without the wrapper fields`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "extensions" to schemaMapOf("display" to schemaMapOf("x" to 100.23, "y" to 200.12))
                )
            ),
            "description" to "a description"
        )

        val flat = migration.migrate(input)

        assertFalse(flat.containsKey("dataModel"), "flat output must not be wrapped")
        assertTrue(flat.containsKey("graphSchemaRepresentation"))
        assertTrue(flat.containsKey("graphMappingRepresentation"))
        assertFalse(flat.containsKey("visualisation"))
        assertFalse(flat.containsKey("description"))
    }

    @Test
    fun `wrapped migration envelopes the data model with visualisation and description`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "extensions" to schemaMapOf("display" to schemaMapOf("x" to 100.23, "y" to 200.12))
                )
            ),
            "description" to "a description"
        )

        val wrapped = GraphSpecDataModelWrappedMigration().migrate(input)

        assertEquals(Version.DATA_MODEL_WRAPPED_V3_0, wrapped.string("version"))
        assertEquals("a description", wrapped.string("description"))
        assertEquals("n1", wrapped.map("visualisation").listOfMaps("nodes").single().string("id"))
        val dataModel = wrapped.map("dataModel")
        assertTrue(dataModel.containsKey("graphSchemaRepresentation"))
        assertTrue(dataModel.containsKey("graphMappingRepresentation"))
        assertTrue(dataModel.containsKey("configurations"))
        assertFalse(dataModel.containsKey("visualisation"))
    }

    @Test
    fun `migrate builds constraint names from property and label when the graph spec has none`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING")),
                    "constraints" to schemaMapOf(
                        "uniq" to schemaMapOf("type" to "UNIQUE", "properties" to listOf("p1"))
                    )
                )
            ),
            "relationships" to schemaMapOf(
                "r1" to schemaMapOf(
                    "type" to "KNOWS",
                    "from" to schemaMapOf("node" to "n1"),
                    "to" to schemaMapOf("node" to "n1"),
                    "properties" to schemaMapOf("rp1" to schemaMapOf("type" to "INTEGER")),
                    "constraints" to schemaMapOf(
                        "rel_uniq" to schemaMapOf("type" to "UNIQUE", "properties" to listOf("rp1"))
                    )
                )
            )
        )

        val graphSchema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")

        val constraints = graphSchema.listOfMaps("constraints")
        assertEquals("p1_Person_uniq", constraints.first { it.string("entityType") == "node" }.string("name"))
        assertEquals("rp1_KNOWS_uniq", constraints.first { it.string("entityType") == "relationship" }.string("name"))
    }

    @Test
    fun `migrate builds index names from property and label when the graph spec has none`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING")),
                    "extensions" to schemaMapOf(
                        "indexes" to schemaMapOf(
                            "idx" to schemaMapOf("type" to "TEXT", "properties" to listOf("p1"))
                        )
                    )
                )
            ),
            "relationships" to schemaMapOf(
                "r1" to schemaMapOf(
                    "type" to "KNOWS",
                    "from" to schemaMapOf("node" to "n1"),
                    "to" to schemaMapOf("node" to "n1"),
                    "properties" to schemaMapOf("rp1" to schemaMapOf("type" to "INTEGER")),
                    "extensions" to schemaMapOf(
                        "indexes" to schemaMapOf(
                            "rel_idx" to schemaMapOf("type" to "TEXT", "properties" to listOf("rp1"))
                        )
                    )
                )
            )
        )

        val graphSchema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")

        val indexes = graphSchema.listOfMaps("indexes")
        assertEquals("p1_Person_text", indexes.first { it.string("entityType") == "node" }.string("name"))
        assertEquals("rp1_KNOWS_text", indexes.first { it.string("entityType") == "relationship" }.string("name"))
    }

    @Test
    fun `migrate keeps a name the graph spec provides`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING")),
                    "constraints" to schemaMapOf(
                        "uniq" to schemaMapOf("type" to "UNIQUE", "properties" to listOf("p1"), "name" to "my_name")
                    ),
                    "extensions" to schemaMapOf(
                        "indexes" to schemaMapOf(
                            "idx" to schemaMapOf("type" to "TEXT", "properties" to listOf("p1"), "name" to "my_index")
                        )
                    )
                )
            )
        )

        val graphSchema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")

        assertEquals("my_name", graphSchema.listOfMaps("constraints")[0].string("name"))
        assertEquals("my_index", graphSchema.listOfMaps("indexes")[0].string("name"))
    }

    @Test
    fun `migrate treats a blank name as absent`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n1" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "Person"),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING")),
                    "constraints" to schemaMapOf(
                        "uniq" to schemaMapOf("type" to "KEY", "properties" to listOf("p1"), "name" to "   ")
                    ),
                    "extensions" to schemaMapOf(
                        "indexes" to schemaMapOf(
                            "idx" to schemaMapOf("type" to "TEXT", "properties" to listOf("p1"), "name" to "")
                        )
                    )
                )
            )
        )

        val graphSchema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")

        assertEquals("p1_Person_key", graphSchema.listOfMaps("constraints")[0].string("name"))
        assertEquals("p1_Person_text", graphSchema.listOfMaps("indexes")[0].string("name"))
    }

    @Test
    fun `a label gets the properties of the node it is the identifier of even when another node implies it first`() {
        val vendorDocument = "VendorDocument" to schemaMapOf(
            "labels" to schemaMapOf("identifier" to "VendorDocument", "implied" to listOf("Document")),
            "properties" to schemaMapOf(
                "documentNumber" to schemaMapOf("type" to "STRING"),
                "vendorDescription" to schemaMapOf("type" to "STRING")
            )
        )
        val document = "Document" to schemaMapOf(
            "labels" to schemaMapOf("identifier" to "Document"),
            "properties" to schemaMapOf(
                "documentNumber" to schemaMapOf("type" to "STRING"),
                "documentTitle" to schemaMapOf("type" to "STRING")
            )
        )

        listOf(listOf(vendorDocument, document), listOf(document, vendorDocument)).forEach { nodes ->
            val input = schemaMapOf("nodes" to schemaMapOf(*nodes.toTypedArray()))
            val nodeLabels = migration.migrate(input)
                .map("graphSchemaRepresentation").map("graphSchema").listOfMaps("nodeLabels")
            val propertyIds = nodeLabels.associate { label ->
                label.string("token") to label.listOfMaps("properties").map { it.string("\$id") }
            }

            assertEquals(
                listOf("nodeLabel:VendorDocument/documentNumber", "vendorDescription"),
                propertyIds["VendorDocument"]
            )
            assertEquals(
                listOf("nodeLabel:Document/documentNumber", "documentTitle"),
                propertyIds["Document"]
            )
        }
    }

    @Test
    fun `labels that are only implied or optional have no properties`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "n" to schemaMapOf(
                    "labels" to schemaMapOf(
                        "identifier" to "Person",
                        "implied" to listOf("Entity"),
                        "optional" to listOf("Employee")
                    ),
                    "properties" to schemaMapOf("p1" to schemaMapOf("type" to "STRING"))
                )
            )
        )

        val nodeLabels = migration.migrate(input)
            .map("graphSchemaRepresentation").map("graphSchema").listOfMaps("nodeLabels")
        val propertyCounts = nodeLabels.associate { it.string("token") to it.listOfMaps("properties").size }

        assertEquals(mapOf("Person" to 1, "Entity" to 0, "Employee" to 0), propertyCounts)
    }

    @Test
    fun `implied and optional labels are refs separate from the identifier label`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "actor" to schemaMapOf(
                    "labels" to schemaMapOf(
                        "identifier" to "Actor",
                        "implied" to listOf("Person"),
                        "optional" to listOf("Director")
                    )
                ),
                "person" to schemaMapOf("labels" to schemaMapOf("identifier" to "Person")),
                "plain" to schemaMapOf("labels" to schemaMapOf("identifier" to "Plain"))
            )
        )

        val graphSchema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")
        val tokensById = graphSchema.listOfMaps("nodeLabels").associate { it.string("\$id") to it.string("token") }
        val nodeObjectTypes = graphSchema.listOfMaps("nodeObjectTypes").associateBy { it.string("\$id") }
        fun SchemaMap.tokens(key: String) =
            listOfMaps(key).map { tokensById.getValue(it.string("\$ref").removePrefix("#")) }

        val actor = nodeObjectTypes.getValue("actor")
        assertEquals(listOf("Actor"), actor.tokens("labels"))
        assertEquals(listOf("Person"), actor.tokens("impliedLabels"))
        assertEquals(listOf("Director"), actor.tokens("optionalLabels"))
        assertEquals(
            nodeObjectTypes.getValue("person").listOfMaps("labels"),
            actor.listOfMaps("impliedLabels"),
            "an implied label references the same label entry as the node identified by it"
        )
        assertFalse(nodeObjectTypes.getValue("plain").containsKey("impliedLabels"))
        assertFalse(nodeObjectTypes.getValue("plain").containsKey("optionalLabels"))
    }

    @Test
    fun `migrate fails for a node without a label`() {
        val missingLabels = schemaMapOf("nodes" to schemaMapOf("n" to schemaMapOf("description" to "no labels")))
        val missingIdentifier = schemaMapOf(
            "nodes" to schemaMapOf("n" to schemaMapOf("labels" to schemaMapOf("implied" to listOf("Entity"))))
        )

        listOf(missingLabels, missingIdentifier).forEach { input ->
            val failure = assertFailsWith<IllegalStateException> { migration.migrate(input) }
            assertTrue(failure.message!!.contains("has no label, set label or labels.identifier"))
        }
    }

    @Test
    fun `aliases cardinality pattern and one_of are migrated`() {
        val input = schemaMapOf(
            "nodes" to schemaMapOf(
                "a" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "A"),
                    "aliases" to listOf("Aa"),
                    "reference" to "ref:n",
                    "properties" to schemaMapOf(
                        "x" to schemaMapOf(
                            "type" to "STRING",
                            "aliases" to listOf("ex"),
                            "reference" to "ref:p",
                            "pattern" to "^[A-Z].*$",
                            "one_of" to listOf("D1", "D2")
                        )
                    )
                ),
                "b" to schemaMapOf("labels" to schemaMapOf("identifier" to "B"))
            ),
            "relationships" to schemaMapOf(
                "r" to schemaMapOf(
                    "type" to "R",
                    "from" to schemaMapOf("node" to "a", "count" to 1),
                    "to" to schemaMapOf("node" to "b", "min_count" to 0, "max_count" to 5),
                    "aliases" to listOf("RR"),
                    "reference" to "ref:r"
                )
            )
        )

        val schema = migration.migrate(input).map("graphSchemaRepresentation").map("graphSchema")

        val nodeType = schema.listOfMaps("nodeObjectTypes").first { it.string("\$id") == "a" }
        assertEquals(listOf("Aa"), nodeType.list("aliases").map { it.toString() })
        val prop = schema.listOfMaps("nodeLabels").first { it.string("token") == "A" }.listOfMaps("properties").single()
        assertEquals(listOf("ex"), prop.list("aliases").map { it.toString() })
        assertEquals("^[A-Z].*$", prop.string("pattern"))
        assertEquals("ref:p", prop.string("reference"))
        assertEquals("ref:n", nodeType.string("reference"))
        assertEquals("ref:r", schema.listOfMaps("relationshipObjectTypes").single().string("reference"))
        assertEquals(listOf("D1", "D2"), prop.list("one_of").map { it.toString() })
        val rel = schema.listOfMaps("relationshipObjectTypes").single()
        assertEquals(listOf("RR"), rel.list("aliases").map { it.toString() })
        assertEquals("#a", rel.map("from").string("\$ref"))
        assertEquals(1, rel.map("from").int("count"))
        assertEquals(0, rel.map("to").int("minCount"))
        assertEquals(5, rel.map("to").int("maxCount"))
        assertNull(rel.map("to").literalOrNull("count"))
    }

    @Test
    fun `long descriptions survive a data model round trip`() {
        val description = "a".repeat(1500)
        val input = schemaMapOf(
            "schema" to Version.schemaUrl(Version.LATEST),
            "nodes" to schemaMapOf(
                "n" to schemaMapOf(
                    "labels" to schemaMapOf("identifier" to "N"),
                    "description" to description,
                    "properties" to schemaMapOf(
                        "p" to schemaMapOf("type" to "STRING", "description" to description)
                    )
                )
            )
        )

        val dataModel = migration.migrate(input)
        val graphSpec = DataModelV3GraphSpecMigration().migrate(dataModel)

        assertEquals(description, graphSpec.map("nodes").map("n").string("description"))
        assertEquals(description, graphSpec.map("nodes").map("n").map("properties").map("p").string("description"))
    }
}
