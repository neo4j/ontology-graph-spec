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
package org.neo4j.spec.graph.validate.relationship

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.property.Property
import org.neo4j.spec.graph.model.relationship.Relationship
import org.neo4j.spec.graph.model.relationship.RelationshipTarget
import org.neo4j.spec.graph.validate.Issue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RelationshipPropertyEmptyNameTest {

    private val validator = RelationshipPropertyEmptyName
    private val model =
        GraphModel(version = "1", id = "test")
    private val target = RelationshipTarget(node = "n:1", label = "Person")

    @Test
    fun `fail when property id is blank`() {
        val rel = Relationship(
            type = "KNOWS",
            from = target,
            to = target,
            properties = mutableMapOf("" to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "r:1", rel, "", rel.properties[""]!!, issues)

        assertEquals(1, issues.size)
        assertEquals("missing_property_name", issues.first().code)
        assertEquals("/relationships/r:1/properties/", issues.first().path)
    }

    @Test
    fun `fail when property id is whitespace only`() {
        val rel = Relationship(
            type = "KNOWS",
            from = target,
            to = target,
            properties = mutableMapOf("  " to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "r:1", rel, "  ", rel.properties["  "]!!, issues)

        assertEquals(1, issues.size)
        assertEquals("missing_property_name", issues.first().code)
    }

    @Test
    fun `pass when the property id is a valid name`() {
        val rel = Relationship(
            type = "KNOWS",
            from = target,
            to = target,
            properties = mutableMapOf("since" to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "r:1", rel, "since", rel.properties["since"]!!, issues)

        assertTrue(issues.isEmpty())
    }
}
