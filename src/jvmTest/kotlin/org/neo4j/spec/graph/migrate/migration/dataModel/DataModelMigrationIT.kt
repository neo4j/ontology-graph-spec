package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.codec.schema.SchemaElement
import org.neo4j.spec.graph.codec.schema.SchemaList
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.SchemaLiteral
import org.neo4j.spec.graph.codec.schema.SchemaNull
import org.neo4j.spec.graph.codec.schema.SchemaPrimitive
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.test.assertEquals

class DataModelMigrationIT {

    @TestFactory
    fun `Round trip`() =
        File(End2EndMigrationTest::class.java.getResource("prod-like")!!.path).listFiles()!!.map { file ->
            dynamicTest("dataset ${file.nameWithoutExtension}") {
                if (file.nameWithoutExtension == "two-nodes-same-name" || file.extension != "json") {
                    // TODO check if there's a good way of combining node labels that can be easily compared e2e
                    return@dynamicTest
                }
                val graphModel = GraphSpec.Json.decodeFromString(file.readText(), Type.DATA_MODEL)
                val graphSpec = GraphSpec {
                    json {
                        encodeDefaults = true
                        prettyPrint = true
                    }
                }
                val output = graphSpec.encodeToString(graphModel, Type.DATA_MODEL, Version.DATA_MODEL_V3_0)
                val format = graphSpec.configuration.format
                val expected = format.decodeFromString(file.readText()) as SchemaMap
                val actual = format.decodeFromString(output) as SchemaMap
                // A data model property id is not carried by the graph spec: the property key is its token, and the
                // reverse migration regenerates the ids. Normalise only those ids and their references.
                normalizePropertyIds(expected, actual)
                // Remove unused configurations
                removeDefaultSizes(actual)
                // Remove fields we don't mind losing in the round-trip
                expected.remove("configurations")
                actual.remove("configurations")
                expected
                    .map("graphMappingRepresentation")
                    .map("dataSourceSchema")
                    .listOfMaps("tableSchemas")
                    .forEach {
                        it.remove("rawType") // Shouldn't be at this level
                        it.remove("expanded")
                    }
                actual
                    .map("graphMappingRepresentation")
                    .map("dataSourceSchema")
                    .listOfMaps("tableSchemas")
                    .forEach {
                        it.remove("expanded")
                    }
                // Legacy data models have explicit nulls for the other entity's reference, they're now omitted IMP-1333
                removeNullEntityReferences(expected)
                // Visualisation node ids may be written with or without a leading '#'
                stripHashesAndDoublePositions(expected)
                stripHashesAndDoublePositions(actual)

                assertEquals(
                    format.encodeToString(recursiveSort(expected)),
                    format.encodeToString(recursiveSort(actual))
                )
            }
        }

    private fun stripHashesAndDoublePositions(schema: SchemaMap) {
        schema.mapOrNull("visualisation")?.listOfMapsOrNull("nodes")?.forEach { vis ->
            vis["id"] = vis.string("id").removePrefix("#")
            val position = vis.map("position")
            position["x"] = asDouble(position.literal("x"))
            position["y"] = asDouble(position.literal("y"))
        }
    }

    private fun asDouble(literal: SchemaPrimitive): SchemaLiteral =
        SchemaLiteral(literal.string.toDouble().toString(), isString = false)

    /**
     * Rewrites the expected document's property ids to the ids the reverse migration generates, matching a property
     * by its owner and token, and updates every reference to it.
     */
    private fun normalizePropertyIds(expected: SchemaMap, actual: SchemaMap) {
        val actualSchema = actual.map("graphSchemaRepresentation").map("graphSchema")
        val actualNodeProperties = actualSchema.listOfMapsOrNull("nodeLabels").orEmpty()
            .associate { it.string("token") to propertiesByToken(it) }
        val actualTypes = actualSchema.listOfMapsOrNull("relationshipTypes").orEmpty()
            .associateBy { it.string("\$id") }
        val actualRelationshipProperties = actualSchema.listOfMapsOrNull("relationshipObjectTypes").orEmpty()
            .associate { objectType ->
                val typeId = objectType.map("type").string("\$ref").removePrefix("#")
                objectType.string("\$id") to propertiesByToken(actualTypes.getValue(typeId))
            }

        val expectedSchema = expected.map("graphSchemaRepresentation").map("graphSchema")
        val expectedLabels = expectedSchema.listOfMapsOrNull("nodeLabels").orEmpty().associateBy { it.string("\$id") }
        val expectedTypes = expectedSchema.listOfMapsOrNull("relationshipTypes").orEmpty().associateBy { it.string("\$id") }
        val expectedNodeObjects = expectedSchema.listOfMapsOrNull("nodeObjectTypes").orEmpty()
            .associateBy { it.string("\$id") }
        val expectedRelationshipObjects = expectedSchema.listOfMapsOrNull("relationshipObjectTypes").orEmpty()
            .associateBy { it.string("\$id") }
        val nodeObjectLabel = expectedNodeObjects.mapValues { (_, node) ->
            node.listOfMaps("labels").first().string("\$ref").removePrefix("#")
        }
        val relationshipObjectType = expectedRelationshipObjects.mapValues { (_, relationship) ->
            relationship.map("type").string("\$ref").removePrefix("#")
        }
        val labelRenames = expectedLabels.mapValues { (_, label) ->
            propertyRenames(label, actualNodeProperties[label.string("token")].orEmpty())
        }
        val typeRenames = expectedTypes.mapValues { (typeId, type) ->
            val objectId = relationshipObjectType.entries.firstOrNull { it.value == typeId }?.key
            propertyRenames(type, objectId?.let { actualRelationshipProperties[it] }.orEmpty())
        }

        expectedLabels.forEach { (labelId, label) -> rekeyProperties(label, labelRenames[labelId].orEmpty()) }
        expectedTypes.forEach { (typeId, type) -> rekeyProperties(type, typeRenames[typeId].orEmpty()) }

        for (element in expectedSchema.listOfMapsOrNull("constraints").orEmpty() +
            expectedSchema.listOfMapsOrNull("indexes").orEmpty()) {
            val nodeLabel = element.mapOrNull("nodeLabel")?.stringOrNull("\$ref")?.removePrefix("#")
            if (nodeLabel != null) rekeyRefs(element.listOfMapsOrNull("properties"), labelRenames[nodeLabel].orEmpty())
            val relationshipType = element.mapOrNull("relationshipType")?.stringOrNull("\$ref")?.removePrefix("#")
            if (relationshipType != null) {
                rekeyRefs(element.listOfMapsOrNull("properties"), typeRenames[relationshipType].orEmpty())
            }
        }

        val extensions = expected.mapOrNull("graphSchemaExtensionsRepresentation")
        extensions?.listOfMapsOrNull("nodeKeyProperties").orEmpty().forEach { entry ->
            val nodeId = entry.map("node").string("\$ref").removePrefix("#")
            val labelId = nodeObjectLabel[nodeId] ?: return@forEach
            rekeyRefs(entry.listOfMapsOrNull("keyProperties"), labelRenames[labelId].orEmpty())
        }
        extensions?.listOfMapsOrNull("relationshipKeyProperties").orEmpty().forEach { entry ->
            val relationshipId = entry.map("relationship").string("\$ref").removePrefix("#")
            val typeId = relationshipObjectType[relationshipId] ?: return@forEach
            rekeyRefs(entry.listOfMapsOrNull("keyProperties"), typeRenames[typeId].orEmpty())
        }

        val mappings = expected.mapOrNull("graphMappingRepresentation") ?: return
        mappings.listOfMapsOrNull("nodeMappings").orEmpty().forEach { mapping ->
            val nodeId = mapping.map("node").string("\$ref").removePrefix("#")
            val labelId = nodeObjectLabel[nodeId] ?: return@forEach
            rekeyPropertyMappings(mapping, labelRenames[labelId].orEmpty())
        }
        mappings.listOfMapsOrNull("relationshipMappings").orEmpty().forEach { mapping ->
            val relationshipId = mapping.map("relationship").string("\$ref").removePrefix("#")
            val typeId = relationshipObjectType[relationshipId] ?: return@forEach
            rekeyPropertyMappings(mapping, typeRenames[typeId].orEmpty())
            val relationship = expectedRelationshipObjects[relationshipId] ?: return@forEach
            for ((field, end) in listOf("fromMappings" to "from", "toMappings" to "to")) {
                val nodeId = relationship.mapOrNull(end)?.stringOrNull("\$ref")?.removePrefix("#") ?: continue
                val labelId = nodeObjectLabel[nodeId] ?: continue
                rekeyMapKeys(mapping.mapOrNull(field), labelRenames[labelId].orEmpty())
            }
        }
    }

    private fun propertiesByToken(owner: SchemaMap): Map<String, String> =
        owner.listOfMapsOrNull("properties").orEmpty().associate { it.string("token") to it.string("\$id") }

    private fun propertyRenames(owner: SchemaMap, actualIdsByToken: Map<String, String>): Map<String, String> =
        owner.listOfMapsOrNull("properties").orEmpty().mapNotNull { property ->
            val actualId = actualIdsByToken[property.string("token")] ?: return@mapNotNull null
            property.string("\$id") to actualId
        }.toMap()

    private fun rekeyProperties(owner: SchemaMap, renames: Map<String, String>) {
        owner.listOfMapsOrNull("properties").orEmpty().forEach { property ->
            val newId = renames[property.string("\$id")] ?: return@forEach
            property.set("\$id", newId)
        }
    }

    private fun rekeyRefs(refs: List<SchemaMap>?, renames: Map<String, String>) {
        refs.orEmpty().forEach { ref ->
            val newId = renames[ref.string("\$ref").removePrefix("#")] ?: return@forEach
            ref.set("\$ref", "#$newId")
        }
    }

    private fun rekeyPropertyMappings(mapping: SchemaMap, renames: Map<String, String>) {
        mapping.listOfMapsOrNull("propertyMappings").orEmpty().forEach { propertyMapping ->
            val property = propertyMapping.map("property")
            val newId = renames[property.string("\$ref").removePrefix("#")] ?: return@forEach
            property.set("\$ref", "#$newId")
        }
    }

    private fun rekeyMapKeys(map: SchemaMap?, renames: Map<String, String>) {
        if (map == null) return
        val rekeyed = linkedMapOf<String, SchemaElement>()
        for ((key, value) in map.content) {
            val oldId = key.removePrefix("#")
            rekeyed["#${renames[oldId] ?: oldId}"] = value
        }
        map.content.clear()
        map.content.putAll(rekeyed)
    }

    private fun removeNullEntityReferences(expected: SchemaMap) {
        val graphSchema = expected.map("graphSchemaRepresentation").map("graphSchema")
        for (key in listOf("constraints", "indexes")) {
            graphSchema.listOfMapsOrNull(key)?.forEach { element ->
                for (reference in listOf("nodeLabel", "relationshipType")) {
                    if (element[reference] is SchemaNull) {
                        element.remove(reference)
                    }
                }
            }
        }
    }

    private fun removeDefaultSizes(actual: SchemaMap) {
        // Remove default size: -1
        actual
            .map("graphMappingRepresentation")
            .map("dataSourceSchema")
            .listOfMaps("tableSchemas")
            .forEach { schema ->
                schema.listOfMaps("fields").forEach {
                    it.remove("size")
                }
            }
    }

    private fun recursiveSort(element: SchemaElement): SchemaElement = when (element) {
        is SchemaMap -> {
            val sorted = sortedMapOf<String, SchemaElement>()
            for ((key, value) in element.content) {
                sorted[key] = recursiveSort(value)
            }
            SchemaMap(sorted)
        }
        is SchemaList -> SchemaList(element.content.map { recursiveSort(it) }.toMutableList())
        else -> element
    }
}
