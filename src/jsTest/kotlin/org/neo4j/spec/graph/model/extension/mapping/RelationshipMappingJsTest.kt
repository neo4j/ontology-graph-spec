package org.neo4j.spec.graph.model.extension.mapping

import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class RelationshipMappingJsTest : JsMappingTest<RelationshipMapping, RelationshipMappingJs>() {

    override fun createClass() = RelationshipMapping(
        relationship = "relationshipId",
        table = "table_name",
        fromNodeIdentifier = mutableListOf(IdentifierMapping(nodeProperty = "a", relationshipColumn = "from_a")),
        toNodeIdentifier = mutableListOf(IdentifierMapping(nodeColumn = "b", relationshipColumn = "to_b")),
        properties = mutableMapOf("prop" to PropertyMapping("field")),
        mode = MappingMode.MERGE,
        matchLabel = "matchLabel",
        identifyingProperties = mutableListOf("key"),
        dependsOn = "other",
        id = "mapping-id"
    )

    override fun toJs(k: RelationshipMapping): RelationshipMappingJs = k.toJs()

    override fun toClass(js: RelationshipMappingJs): RelationshipMapping = js.toClass()

    override fun verifyJsObject(jsObject: RelationshipMappingJs) {
        assertEquals("RELATIONSHIP", jsObject.type)
        assertEquals("table_name", jsObject.table)
        assertEquals("a", jsObject.fromNodeIdentifier.single().nodeProperty)
        assertEquals("from_a", jsObject.fromNodeIdentifier.single().relationshipColumn)
        assertEquals("b", jsObject.toNodeIdentifier.single().nodeColumn)
        assertJsEquals(propertyMappingJs("field"), jsObject.properties["prop"])
        assertEquals("MERGE", jsObject.mode)
        assertEquals("matchLabel", jsObject.matchLabel)
        assertContentEquals(arrayOf("key"), jsObject.identifyingProperties)
        assertEquals("other", jsObject.dependsOn)
        assertEquals("mapping-id", jsObject.id)
    }

}
