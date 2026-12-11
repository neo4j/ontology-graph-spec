package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.neo4j.spec.graph.model.VersionException
import org.neo4j.spec.graph.model.node.Labels
import org.neo4j.spec.graph.model.node.Node
import org.neo4j.spec.graph.model.property.Neo4jType
import org.neo4j.spec.graph.model.property.Property
import org.neo4j.spec.graph.resourceAsString
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class End2EndMigrationTest {

    private val fixtures = listOf(
        "adventureworks-sales.json",
        "chinook.json",
        "dvd-rental.json",
        "flights.json",
        "ldbc.json",
        "new-fields.json",
        "northwind.json",
        "pandc.json",
        "vector-embeddings.json"
    )

    @TestFactory
    fun `round trip examples`() = fixtures.map { name ->
        dynamicTest(name.removeSuffix(".json")) {
            val input = End2EndMigrationTest::class.resourceAsString("prod-like/$name")
            val expected = End2EndMigrationTest::class.resourceAsString("prod-like/${name.replace(".json", ".yaml")}")

            val model = GraphSpec.Json.decodeFromString(input, Type.DATA_MODEL)

            val output = GraphSpec.Yaml.encodeToString(model)

            assertEquals(expected, output)
        }
    }


    @TestFactory
    fun `graph-spec round trip examples`() = fixtures.map { name ->
        dynamicTest(name.removeSuffix(".json")) {
            val input = End2EndMigrationTest::class.resourceAsString("prod-like/$name")
            val json = GraphSpec.Json.encodeToString(GraphSpec.Json.decodeFromString(input, Type.DATA_MODEL))

            val model = GraphSpec.Json.decodeFromString(json, Type.GRAPH_SPEC)
            val output = GraphSpec.Json.encodeToString(model)

            assertEquals(json, output)
        }
    }

    @TestFactory
    fun `decoding a graph-spec model with an unsupported version fails`() = mapOf(
        GraphSpec.Json to """{"schema":"https://neo4j.com/docs/ontology-graph-spec/4.0.0/schema.json","version":"1","id":"test"}""",
        GraphSpec.Yaml to """
            schema: "https://neo4j.com/docs/ontology-graph-spec/4.0.0/schema.json"
            version: "1"
            id: "test"
        """.trimIndent(),
    ).map { (graphSpec, input) ->
        dynamicTest(graphSpec.configuration.format.javaClass.toString()) {
            val failure = assertFailsWith<VersionException> {
                graphSpec.decodeFromString(input, Type.GRAPH_SPEC)
            }

            assertTrue(
                failure.message!!.contains("Unsupported migration from graph_spec:4.0.0 to graph_spec:${Version.LATEST}"),
                "unexpected message: ${failure.message}"
            )
        }
    }

    @TestFactory
    fun `decoding a graph-spec model without a schema fails`() = mapOf(
        GraphSpec.Json to """{"version":"1","id":"test"}""",
        GraphSpec.Yaml to """
            version: "1"
            id: "test"
        """.trimIndent(),
    ).map { (graphSpec, input) ->
        dynamicTest(graphSpec.configuration.format.javaClass.toString()) {
            val failure = assertFailsWith<Exception> {
                graphSpec.decodeFromString(input, Type.GRAPH_SPEC)
            }

            assertTrue(failure.message!!.contains("schema"), "unexpected message: ${failure.message}")
        }
    }

    @Test
    fun `wrapped round trip keeps visualisation in the envelope`() {
        val input = End2EndMigrationTest::class.resourceAsString("prod-like/northwind.json")
        val model = GraphSpec.Json.decodeFromString(input, Type.DATA_MODEL)

        val wrapped = GraphSpec.Json.encodeToString(model, Type.DATA_MODEL_WRAPPED, Version.DATA_MODEL_V3_0)

        val envelope = GraphSpec.Json.configuration.format.decodeFromString(wrapped) as SchemaMap
        assertEquals(Version.DATA_MODEL_WRAPPED_V3_0, envelope.string("version"))
        assertTrue(envelope.map("visualisation").listOfMaps("nodes").isNotEmpty())
        val dataModel = envelope.map("dataModel")
        assertEquals(Version.DATA_MODEL_V3_0, dataModel.string("version"))
        assertFalse(dataModel.containsKey("visualisation"))

        val decoded = GraphSpec.Json.decodeFromString(wrapped, Type.DATA_MODEL_WRAPPED)
        assertEquals(GraphSpec.Json.encodeToString(model), GraphSpec.Json.encodeToString(decoded))
    }

    @Test
    fun `ANY and UUID properties survive a data model round trip`() {
        val graphSpec = GraphModel(
            version = "1",
            id = "test",
            nodes = mutableMapOf(
                "Person" to Node(
                    labels = Labels("Person"),
                    properties = mutableMapOf(
                        "anything" to Property(Neo4jType.ANY),
                        "id" to Property(Neo4jType.UUID),
                        "name" to Property(Neo4jType.STRING)
                    )
                )
            )
        )

        val encoded = GraphSpec.Json.encodeToString(graphSpec, Type.DATA_MODEL, Version.DATA_MODEL_V3_0)

        val dataModel = GraphSpec.Json.configuration.format.decodeFromString(encoded) as SchemaMap
        val types = dataModel.map("graphSchemaRepresentation").map("graphSchema").listOfMaps("nodeLabels").single()
            .listOfMaps("properties").associate { it.string("token") to it.map("type").string("type") }
        assertEquals(mapOf("anything" to "any", "id" to "uuid", "name" to "string"), types)

        val properties = GraphSpec.Json.decodeFromString(encoded, Type.DATA_MODEL).nodes.values.single().properties
        assertEquals(Neo4jType.ANY, properties.getValue("anything").type)
        assertEquals(Neo4jType.UUID, properties.getValue("id").type)
        assertEquals(Neo4jType.STRING, properties.getValue("name").type)
    }

    @Test
    fun `graph-spec 1_0_0 model migrates to latest`() {
        val input = """{"schema":"${Version.schemaUrl(Version.V1)}","version":"1","id":"test",
            "nodes":{"n:0":{"labels":{"identifier":"Person"},"properties":{"name":{"type":"STRING","name":"name"}}}}}"""

        val model = GraphSpec.Json.decodeFromString(input, Type.GRAPH_SPEC)

        assertEquals(Version.schemaUrl(Version.LATEST), model.schema)
        assertTrue(model.nodes.getValue("n:0").properties.containsKey("name"))
        assertTrue(model.nodes.getValue("n:0").properties.getValue("name").aliases.isEmpty())
    }
}
