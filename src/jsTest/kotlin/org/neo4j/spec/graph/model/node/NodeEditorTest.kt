package org.neo4j.spec.graph.model.node

import js.objects.recordOf
import org.neo4j.spec.graph.model.GraphModelJs
import org.neo4j.spec.graph.model.graphModelJs
import org.neo4j.spec.graph.model.index.FullTextIndexOptionJs
import org.neo4j.spec.graph.model.index.fullTextIndexOptionJs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NodeEditorTest {

    private lateinit var model: GraphModelJs
    private val nodeId = "node-1"

    @BeforeTest
    fun setup() {
        val initialNode = nodeJs(id = nodeId)

        model = graphModelJs(
            version = "1.0",
            id = "test",
            nodes = recordOf(nodeId to initialNode),
        )
    }

    @Test
    fun testLabelOperations() {
        // Test Identifying Label
        NodeEditor.setIdentifyingLabel(model, nodeId, "Person")
        assertEquals("Person", model.nodes[nodeId]?.labels?.identifier)

        // Test Implied Labels
        NodeEditor.addImpliedLabel(model, nodeId, "Entity")
        assertEquals(true, model.nodes[nodeId]?.labels?.implied?.contains("Entity"))

        NodeEditor.removeImpliedLabel(model, nodeId, "Entity")
        assertNotEquals(true, model.nodes[nodeId]?.labels?.implied?.contains("Entity"))

        // Test Optional Labels
        NodeEditor.addOptionalLabel(model, nodeId, "Student")
        assertEquals(true, model.nodes[nodeId]?.labels?.optional?.contains("Student"))

        NodeEditor.removeOptionalLabel(model, nodeId, "Student")
        assertNotEquals(true, model.nodes[nodeId]?.labels?.optional?.contains("Student"))
    }

    @Test
    fun testPropertyLifecycle() {
        // Add Property
        val propId = NodeEditor.addProperty(model, nodeId)
        assertNotNull(model.nodes[nodeId]?.properties?.get(propId))

        // Set Property Attributes
        NodeEditor.setPropertyName(model, nodeId, propId, "age")
        NodeEditor.setPropertyType(model, nodeId, "age", "Integer")
        NodeEditor.setPropertyDimension(model, nodeId, "age", 123)
        NodeEditor.setPropertyMustExist(model, nodeId, "age", false)
        NodeEditor.setPropertyUnique(model, nodeId, "age", true)

        val prop = model.nodes[nodeId]?.properties?.get("age")
        assertEquals(123, prop?.dimension)

        NodeEditor.setPropertyDimension(model, nodeId, "age", null)
        assertNull(model.nodes[nodeId]?.properties?.get("age")?.dimension)

        // Remove Property
        NodeEditor.removeProperty(model, nodeId, "age")
        assertNull(model.nodes[nodeId]?.properties?.get("age"))
    }

    @Test
    fun testConstraintOperations() {
        val constraintId = NodeEditor.addConstraint(
            model = model,
            nodeId = nodeId,
            type = "UNIQUENESS"
        )

        val node = model.nodes[nodeId]!!
        assertNotNull(node.constraints[constraintId])
        assertEquals("UNIQUENESS", node.constraints[constraintId]?.type)

        // Update Type
        NodeEditor.setConstraintType(model, nodeId, constraintId, "NODE_KEY")
        assertEquals("NODE_KEY", node.constraints[constraintId]?.type)

        // Property Management
        NodeEditor.addConstraintProperty(model, nodeId, constraintId, "email")
        assertEquals(true, node.constraints[constraintId]?.properties?.contains("email"))

        NodeEditor.removeConstraintProperty(model, nodeId, constraintId, "email")
        assertNotEquals(true, node.constraints[constraintId]?.properties?.contains("email"))
    }

    @Test
    fun testIndexOperations() {
        val indexId = NodeEditor.addIndex(
            model = model,
            nodeId = nodeId,
            type = "RANGE",
            labels = arrayOf("User")
        )

        val node = model.nodes[nodeId]!!
        assertNotNull(node.extensions.indexes[indexId])

        // Test Type
        NodeEditor.setIndexType(model, nodeId, indexId, "TEXT")
        assertEquals("TEXT", node.extensions.indexes[indexId]?.type)

        // Test Labels
        NodeEditor.addIndexLabel(model, nodeId, indexId, "Account")
        assertEquals(true, node.extensions.indexes[indexId]?.labels?.contains("Account"))

        NodeEditor.removeIndexLabel(model, nodeId, indexId, "User")
        assertNotEquals(true, node.extensions.indexes[indexId]?.labels?.contains("User"))

        // Test Properties
        NodeEditor.addIndexProperty(model, nodeId, indexId, "username")
        assertEquals(true, node.extensions.indexes[indexId]?.properties?.contains("username"))

        NodeEditor.removeIndexProperty(model, nodeId, indexId, "username")
        assertNotEquals(true, node.extensions.indexes[indexId]?.properties?.contains("username"))

        // Test Options
        NodeEditor.setIndexOption(model, nodeId, indexId, fullTextIndexOptionJs(analyzer = "analyzer"))
        assertEquals("analyzer", (node.extensions.indexes[indexId]?.options as? FullTextIndexOptionJs)?.analyzer)

        NodeEditor.removeIndexOption(model, nodeId, indexId)
        assertNull(node.extensions.indexes[indexId]?.options)
    }

    @Test
    fun testErrorHandling() {
        // Verify that passing a non-existent nodeId throws an exception (via getOrThrow)
        // Verify that passing a non-existent propertyId throws an exception
        assertFails {
            NodeEditor.setPropertyName(model, nodeId, "fake-prop", "name")
        }
    }
}
