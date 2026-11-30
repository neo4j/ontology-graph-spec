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
package org.neo4j.spec.graph.validate

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.node.Labels
import org.neo4j.spec.graph.model.node.Node
import org.neo4j.spec.graph.model.node.NodeConstraint
import org.neo4j.spec.graph.model.node.extension.NodeExtensions
import org.neo4j.spec.graph.model.node.extension.NodeIndex
import org.neo4j.spec.graph.model.property.Property
import org.neo4j.spec.graph.model.relationship.Relationship
import org.neo4j.spec.graph.model.relationship.RelationshipConstraint
import org.neo4j.spec.graph.model.relationship.RelationshipTarget
import org.neo4j.spec.graph.model.relationship.extension.RelationshipExtensions
import org.neo4j.spec.graph.model.relationship.extension.RelationshipIndex
import org.neo4j.spec.graph.model.type.ConstraintType
import org.neo4j.spec.graph.model.type.IndexType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IndexOrConstraintNameConflictTest {

    private val validator = IndexOrConstraintNameConflict

    private fun index(
        name: String?,
        properties: List<String>,
        label: String = "Person",
        type: IndexType = IndexType.RANGE
    ) = NodeIndex(
        type = type,
        labels = mutableListOf(label),
        properties = properties.toMutableList(),
        name = name
    )

    private fun constraint(name: String?, properties: List<String>, type: ConstraintType = ConstraintType.UNIQUE) =
        NodeConstraint(
            type = type,
            properties = properties.toMutableList(),
            name = name
        )

    private fun node(
        indexes: Map<String, NodeIndex> = emptyMap(),
        constraints: Map<String, NodeConstraint> = emptyMap(),
        label: String = "Person"
    ) = Node(
        labels = Labels(identifier = label),
        properties = mutableMapOf("id" to Property(), "name" to Property()),
        extensions = NodeExtensions(indexes = indexes.toMutableMap()),
        constraints = constraints.toMutableMap()
    )

    private fun relationshipIndex(name: String?, properties: List<String>) = RelationshipIndex(
        type = IndexType.RANGE,
        properties = properties.toMutableList(),
        name = name
    )

    private fun relationshipConstraint(name: String?, properties: List<String>) = RelationshipConstraint(
        type = ConstraintType.UNIQUE,
        properties = properties.toMutableList(),
        name = name
    )

    private fun relationship(
        indexes: Map<String, RelationshipIndex> = emptyMap(),
        constraints: Map<String, RelationshipConstraint> = emptyMap(),
        type: String = "KNOWS"
    ) = Relationship(
        type = type,
        from = RelationshipTarget(node = "personNode"),
        to = RelationshipTarget(node = "personNode"),
        properties = mutableMapOf("since" to Property()),
        extensions = RelationshipExtensions(indexes = indexes.toMutableMap()),
        constraints = constraints.toMutableMap()
    )

    private fun validate(vararg nodes: Pair<String, Node>): List<Issue> = validate(nodes.toMap(), emptyMap())

    private fun validate(nodes: Map<String, Node>, relationships: Map<String, Relationship>): List<Issue> {
        val model = GraphModel(version = "1", id = "test")
        model.nodes.putAll(nodes)
        model.relationships.putAll(relationships)
        val issues = mutableListOf<Issue>()
        validator.validate(model, issues)
        return issues
    }

    @Test
    fun `fail when indexes sharing a name have identical definitions`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index("dup", listOf("id")),
                "i2" to index("dup", listOf("id"))
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size)
        assertTrue(issues.all { it.code == "duplicate_index_or_constraint_name" })
        assertEquals(
            setOf("/nodes/personNode/extensions/indexes/i1/name", "/nodes/personNode/extensions/indexes/i2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when indexes sharing a name differ only in property order`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index("dup", listOf("id", "name")),
                "i2" to index("dup", listOf("name", "id"))
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size)
    }

    @Test
    fun `fail when indexes sharing a name have different index types`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index("dup", listOf("id"), type = IndexType.RANGE),
                "i2" to index("dup", listOf("id"), type = IndexType.TEXT)
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size, "Every index sharing the bad name is flagged")
        assertTrue(issues.all { it.code == "duplicate_index_or_constraint_name" })
        assertEquals(
            setOf("/nodes/personNode/extensions/indexes/i1/name", "/nodes/personNode/extensions/indexes/i2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when three indexes share a name`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index("dup", listOf("id")),
                "i2" to index("dup", listOf("id")),
                "i3" to index("dup", listOf("name"))
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(3, issues.size)
    }

    @Test
    fun `fail when indexes on different nodes share a name`() {
        // Name scope is the whole model.
        // ARRANGE
        val personNode = node(indexes = mapOf("i1" to index("dup", listOf("id"), label = "Person")))
        val movieNode = node(
            indexes = mapOf("i2" to index("dup", listOf("id"), label = "Movie")),
            label = "Movie"
        )

        // ACT
        val issues = validate("personNode" to personNode, "movieNode" to movieNode)

        // ASSERT
        assertEquals(2, issues.size)
        assertEquals(
            setOf("/nodes/personNode/extensions/indexes/i1/name", "/nodes/movieNode/extensions/indexes/i2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when constraints sharing a name have identical definitions`() {
        // ARRANGE
        val node = node(
            constraints = mapOf(
                "c1" to constraint("dup", listOf("id")),
                "c2" to constraint("dup", listOf("id"))
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size)
        assertEquals(
            setOf("/nodes/personNode/constraints/c1/name", "/nodes/personNode/constraints/c2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when constraints sharing a name have different constraint types`() {
        // ARRANGE
        val node = node(
            constraints = mapOf(
                "c1" to constraint("dup", listOf("id"), type = ConstraintType.UNIQUE),
                "c2" to constraint("dup", listOf("id"), type = ConstraintType.KEY)
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size)
        assertEquals(
            setOf("/nodes/personNode/constraints/c1/name", "/nodes/personNode/constraints/c2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when an index and a constraint share a name`() {
        // ARRANGE
        val node = node(
            indexes = mapOf("i1" to index("dup", listOf("id"))),
            constraints = mapOf("c1" to constraint("dup", listOf("id")))
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(2, issues.size)
        assertEquals(
            setOf("/nodes/personNode/extensions/indexes/i1/name", "/nodes/personNode/constraints/c1/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when an index shares a name with two identical constraints`() {
        // ARRANGE
        val node = node(
            indexes = mapOf("i1" to index("dup", listOf("id"))),
            constraints = mapOf(
                "c1" to constraint("dup", listOf("id")),
                "c2" to constraint("dup", listOf("id"))
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertEquals(3, issues.size)
    }

    @Test
    fun `fail when a node index and a relationship constraint share a name`() {
        // ARRANGE
        val personNode = node(indexes = mapOf("i1" to index("dup", listOf("id"))))
        val knows = relationship(constraints = mapOf("c1" to relationshipConstraint("dup", listOf("since"))))

        // ACT
        val issues = validate(mapOf("personNode" to personNode), mapOf("knows" to knows))

        // ASSERT
        assertEquals(2, issues.size)
        assertTrue(issues.all { it.code == "duplicate_index_or_constraint_name" })
        assertEquals(
            setOf("/nodes/personNode/extensions/indexes/i1/name", "/relationships/knows/constraints/c1/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when a node constraint and a relationship index share a name`() {
        // ARRANGE
        val personNode = node(constraints = mapOf("c1" to constraint("dup", listOf("id"))))
        val knows = relationship(indexes = mapOf("i1" to relationshipIndex("dup", listOf("since"))))

        // ACT
        val issues = validate(mapOf("personNode" to personNode), mapOf("knows" to knows))

        // ASSERT
        assertEquals(
            setOf("/nodes/personNode/constraints/c1/name", "/relationships/knows/extensions/indexes/i1/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when a relationship index and constraint share a name`() {
        // ARRANGE
        val knows = relationship(
            indexes = mapOf("i1" to relationshipIndex("dup", listOf("since"))),
            constraints = mapOf("c1" to relationshipConstraint("dup", listOf("since")))
        )

        // ACT
        val issues = validate(emptyMap(), mapOf("knows" to knows))

        // ASSERT
        assertEquals(
            setOf("/relationships/knows/extensions/indexes/i1/name", "/relationships/knows/constraints/c1/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `fail when constraints on different relationships share a name`() {
        // ARRANGE
        val knows = relationship(constraints = mapOf("c1" to relationshipConstraint("dup", listOf("since"))))
        val likes = relationship(
            constraints = mapOf("c2" to relationshipConstraint("dup", listOf("since"))),
            type = "LIKES"
        )

        // ACT
        val issues = validate(emptyMap(), mapOf("knows" to knows, "likes" to likes))

        // ASSERT
        assertEquals(
            setOf("/relationships/knows/constraints/c1/name", "/relationships/likes/constraints/c2/name"),
            issues.mapNotNull { it.path }.toSet()
        )
    }

    @Test
    fun `pass when names differ only in case or surrounding whitespace`() {
        // Neo4j compares names exactly.
        // ARRANGE
        val personNode = node(
            indexes = mapOf("i1" to index("dup", listOf("id"))),
            constraints = mapOf("c1" to constraint("Dup", listOf("id")))
        )
        val knows = relationship(constraints = mapOf("c2" to relationshipConstraint("dup ", listOf("since"))))

        // ACT
        val issues = validate(mapOf("personNode" to personNode), mapOf("knows" to knows))

        // ASSERT
        assertTrue(issues.isEmpty())
    }

    @Test
    fun `pass when names are missing or blank`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index(null, listOf("id")),
                "i2" to index(null, listOf("name")),
                "i3" to index("", listOf("id")),
                "i4" to index("", listOf("name")),
                "i5" to index(" ", listOf("id")),
                "i6" to index(" ", listOf("name"))
            ),
            constraints = mapOf(
                "c1" to constraint(null, listOf("id")),
                "c2" to constraint("", listOf("id")),
                "c3" to constraint(" ", listOf("name")),
                "c4" to constraint(" ", listOf("id"), type = ConstraintType.KEY)
            )
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertTrue(issues.isEmpty(), "Unnamed indexes and constraints are not name conflicts")
    }

    @Test
    fun `pass when names are distinct`() {
        // ARRANGE
        val node = node(
            indexes = mapOf(
                "i1" to index("a", listOf("id")),
                "i2" to index("b", listOf("name"))
            ),
            constraints = mapOf("c1" to constraint("c", listOf("id")))
        )

        // ACT
        val issues = validate("personNode" to node)

        // ASSERT
        assertTrue(issues.isEmpty())
    }
}
