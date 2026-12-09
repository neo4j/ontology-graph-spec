package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.GraphSpec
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
                // A data model property id is not carried by the graph spec: the property key is its token. Each
                // round trip therefore regenerates the `$id`s, and the model is the stable thing to compare.
                val output = graphSpec.encodeToString(graphModel, Type.DATA_MODEL, Version.DATA_MODEL_V3_0)
                val roundTripped = GraphSpec.Json.decodeFromString(output, Type.DATA_MODEL)

                // Visualisations are not round-tripped yet (#IMP-994), as the previous version of this test also
                // excluded them.
                assertEquals(graphModel.withoutDisplay(), roundTripped.withoutDisplay())
            }
        }

    private fun org.neo4j.spec.graph.model.GraphModel.withoutDisplay() = copy(
        nodes = nodes.mapValues { (_, node) ->
            node.copy(extensions = node.extensions.copy(display = null))
        }.toMutableMap()
    )
}
