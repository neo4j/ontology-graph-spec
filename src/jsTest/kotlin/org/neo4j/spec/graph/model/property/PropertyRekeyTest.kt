package org.neo4j.spec.graph.model.property

import js.objects.recordOf
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.extension.graphModelExtensionsJs
import org.neo4j.spec.graph.model.extension.mapping.MappingJs
import org.neo4j.spec.graph.model.extension.mapping.NodeMappingJs
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMappingJs
import org.neo4j.spec.graph.model.extension.mapping.identifierMappingJs
import org.neo4j.spec.graph.model.extension.mapping.nodeMappingJs
import org.neo4j.spec.graph.model.extension.mapping.propertyMappingJs
import org.neo4j.spec.graph.model.extension.mapping.relationshipMappingJs
import org.neo4j.spec.graph.model.graphModelJs
import org.neo4j.spec.graph.model.node.NodeEditor
import org.neo4j.spec.graph.model.node.extension.nodeExtensionsJs
import org.neo4j.spec.graph.model.node.extension.nodeIndexJs
import org.neo4j.spec.graph.model.node.labelsJs
import org.neo4j.spec.graph.model.node.nodeConstraintJs
import org.neo4j.spec.graph.model.node.nodeJs
import org.neo4j.spec.graph.model.toMap
import org.neo4j.spec.graph.model.relationship.RelationshipEditor
import org.neo4j.spec.graph.model.relationship.relationshipConstraintJs
import org.neo4j.spec.graph.model.relationship.relationshipJs
import org.neo4j.spec.graph.model.relationship.relationshipTargetJs
import org.neo4j.spec.graph.model.relationship.extension.relationshipExtensionsJs
import org.neo4j.spec.graph.model.relationship.extension.relationshipIndexJs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PropertyRekeyTest {

    @Test
    fun `renaming a node property updates constraints indexes and mappings`() {
        val model = graphModelJs(
            version = "1",
            id = "test",
            nodes = recordOf(
                "n:0" to nodeJs(
                    labels = labelsJs("Person"),
                    properties = recordOf("old" to propertyJs(id = "old")),
                    constraints = recordOf("c" to nodeConstraintJs("UNIQUE", arrayOf("old"))),
                    extensions = nodeExtensionsJs(
                        indexes = recordOf("i" to nodeIndexJs("RANGE", arrayOf("Person"), arrayOf("old")))
                    ),
                    id = "n:0"
                )
            ),
            relationships = recordOf(
                "r:0" to relationshipJs(
                    type = "KNOWS",
                    from = relationshipTargetJs(node = "n:0"),
                    to = relationshipTargetJs(node = "n:0"),
                    id = "r:0"
                )
            ),
            extensions = graphModelExtensionsJs(
                dataSourceMappings = recordOf(
                    "load" to arrayOf<MappingJs>(
                        nodeMappingJs(
                            node = "n:0",
                            table = "t",
                            properties = recordOf("old" to propertyMappingJs("col")),
                            mode = "MERGE",
                            matchLabel = null,
                            identifyingProperties = arrayOf("old")
                        ),
                        relationshipMappingJs(
                            relationship = "r:0",
                            table = "rt",
                            fromNodeIdentifier = arrayOf(identifierMappingJs(nodeProperty = "old", relationshipColumn = "from")),
                            toNodeIdentifier = arrayOf(identifierMappingJs(nodeProperty = "old", relationshipColumn = "to")),
                            properties = emptyRecord(),
                            mode = "MERGE",
                            matchLabel = null,
                            identifyingProperties = emptyArray()
                        )
                    )
                )
            )
        )

        NodeEditor.setPropertyName(model, "n:0", "old", "new")

        val node = model.nodes["n:0"]!!
        assertNull(node.properties["old"])
        val property = assertNotNull(node.properties["new"])
        assertEquals("new", property.id)
        assertEquals(listOf("new"), node.constraints["c"]!!.properties.toList())
        assertEquals(listOf("new"), node.extensions.indexes["i"]!!.properties.toList())

        val nodeMapping = model.extensions.dataSourceMappings["load"]!![0] as NodeMappingJs
        assertNull(nodeMapping.properties["old"])
        assertNotNull(nodeMapping.properties["new"])
        assertEquals(listOf("new"), nodeMapping.identifyingProperties.toList())

        val relationshipMapping = model.extensions.dataSourceMappings["load"]!![1] as RelationshipMappingJs
        assertEquals("new", relationshipMapping.fromNodeIdentifier[0].nodeProperty)
        assertEquals("new", relationshipMapping.toNodeIdentifier[0].nodeProperty)
    }

    @Test
    fun `renaming a relationship property updates constraints indexes and mappings`() {
        val model = graphModelJs(
            version = "1",
            id = "test",
            relationships = recordOf(
                "r:0" to relationshipJs(
                    type = "KNOWS",
                    from = relationshipTargetJs(node = "n:0"),
                    to = relationshipTargetJs(node = "n:0"),
                    properties = recordOf("old" to propertyJs(id = "old")),
                    constraints = recordOf("c" to relationshipConstraintJs("UNIQUE", arrayOf("old"))),
                    extensions = relationshipExtensionsJs(
                        indexes = recordOf("i" to relationshipIndexJs("RANGE", arrayOf("old")))
                    ),
                    id = "r:0"
                )
            ),
            extensions = graphModelExtensionsJs(
                dataSourceMappings = recordOf(
                    "load" to arrayOf<MappingJs>(
                        relationshipMappingJs(
                            relationship = "r:0",
                            table = "rt",
                            fromNodeIdentifier = emptyArray(),
                            toNodeIdentifier = emptyArray(),
                            properties = recordOf("old" to propertyMappingJs("col")),
                            mode = "MERGE",
                            matchLabel = null,
                            identifyingProperties = arrayOf("old")
                        )
                    )
                )
            )
        )

        RelationshipEditor.setPropertyName(model, "r:0", "old", "new")

        val relationship = model.relationships["r:0"]!!
        assertNull(relationship.properties["old"])
        val property = assertNotNull(relationship.properties["new"])
        assertEquals("new", property.id)
        assertEquals(listOf("new"), relationship.constraints["c"]!!.properties.toList())
        assertEquals(listOf("new"), relationship.extensions.indexes["i"]!!.properties.toList())

        val mapping = model.extensions.dataSourceMappings["load"]!![0] as RelationshipMappingJs
        assertNull(mapping.properties["old"])
        assertNotNull(mapping.properties["new"])
        assertEquals(listOf("new"), mapping.identifyingProperties.toList())
    }

    @Test
    fun `an unknown property fails even when the name is unchanged`() {
        val nodeModel = graphModelJs(version = "1", id = "test", nodes = recordOf("n:0" to nodeJs(id = "n:0")))
        assertFailsWith<IllegalStateException> {
            NodeEditor.setPropertyName(nodeModel, "n:0", "missing", "missing")
        }
        assertFailsWith<IllegalStateException> {
            NodeEditor.setPropertyName(nodeModel, "missing", "missing", "missing")
        }

        val relationshipModel = graphModelJs(
            version = "1",
            id = "test",
            relationships = recordOf("r:0" to relationshipJs(type = "KNOWS", id = "r:0"))
        )
        assertFailsWith<IllegalStateException> {
            RelationshipEditor.setPropertyName(relationshipModel, "r:0", "missing", "missing")
        }
        assertFailsWith<IllegalStateException> {
            RelationshipEditor.setPropertyName(relationshipModel, "missing", "missing", "missing")
        }
    }

    @Test
    fun `renaming a node property keeps its position`() {
        val model = graphModelJs(
            version = "1",
            id = "test",
            nodes = recordOf(
                "n:0" to nodeJs(
                    properties = recordOf(
                        "a" to propertyJs(id = "a"),
                        "b" to propertyJs(id = "b"),
                        "c" to propertyJs(id = "c")
                    ),
                    id = "n:0"
                )
            )
        )

        NodeEditor.setPropertyName(model, "n:0", "a", "renamed")

        assertEquals(listOf("renamed", "b", "c"), model.nodes["n:0"]!!.properties.toMap().keys.toList())
    }

    @Test
    fun `renaming a mapping property keeps its position`() {
        val model = graphModelJs(
            version = "1",
            id = "test",
            nodes = recordOf(
                "n:0" to nodeJs(
                    properties = recordOf("a" to propertyJs(id = "a"), "b" to propertyJs(id = "b")),
                    id = "n:0"
                )
            ),
            extensions = graphModelExtensionsJs(
                dataSourceMappings = recordOf(
                    "load" to arrayOf<MappingJs>(
                        nodeMappingJs(
                            node = "n:0",
                            table = "t",
                            properties = recordOf(
                                "a" to propertyMappingJs("a_col"),
                                "b" to propertyMappingJs("b_col")
                            ),
                            mode = "MERGE",
                            matchLabel = null,
                            identifyingProperties = arrayOf("a")
                        )
                    )
                )
            )
        )

        NodeEditor.setPropertyName(model, "n:0", "a", "renamed")

        val mapping = model.extensions.dataSourceMappings["load"]!![0] as NodeMappingJs
        assertEquals(listOf("renamed", "b"), mapping.properties.toMap().keys.toList())
    }

    @Test
    fun `renaming to a blank name fails`() {
        val nodeModel = graphModelJs(
            version = "1",
            id = "test",
            nodes = recordOf("n:0" to nodeJs(properties = recordOf("old" to propertyJs(id = "old")), id = "n:0"))
        )
        assertFailsWith<IllegalArgumentException> {
            NodeEditor.setPropertyName(nodeModel, "n:0", "old", "")
        }
        assertFailsWith<IllegalArgumentException> {
            NodeEditor.setPropertyName(nodeModel, "n:0", "old", "   ")
        }
        assertNotNull(nodeModel.nodes["n:0"]!!.properties["old"])

        val relationshipModel = graphModelJs(
            version = "1",
            id = "test",
            relationships = recordOf(
                "r:0" to relationshipJs(
                    type = "KNOWS",
                    properties = recordOf("old" to propertyJs(id = "old")),
                    id = "r:0"
                )
            )
        )
        assertFailsWith<IllegalArgumentException> {
            RelationshipEditor.setPropertyName(relationshipModel, "r:0", "old", "")
        }
        assertFailsWith<IllegalArgumentException> {
            RelationshipEditor.setPropertyName(relationshipModel, "r:0", "old", "   ")
        }
    }
}
