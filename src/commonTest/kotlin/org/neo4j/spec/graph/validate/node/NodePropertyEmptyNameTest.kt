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
package org.neo4j.spec.graph.validate.node

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.node.Labels
import org.neo4j.spec.graph.model.node.Node
import org.neo4j.spec.graph.model.property.Property
import org.neo4j.spec.graph.validate.Issue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NodePropertyEmptyNameTest {

    private val validator = NodePropertyEmptyName
    private val model =
        GraphModel(version = "1", id = "test")

    @Test
    fun `fail when property id is blank`() {
        val node = Node(
            labels = Labels(identifier = "Person"),
            properties = mutableMapOf("" to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "n:1", node, "", node.properties[""]!!, issues)

        assertEquals(1, issues.size)
        assertEquals("missing_property_name", issues.first().code)
        assertEquals("/nodes/n:1/properties/", issues.first().path)
    }

    @Test
    fun `fail when property id is whitespace only`() {
        val node = Node(
            labels = Labels(identifier = "Person"),
            properties = mutableMapOf("  " to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "n:1", node, "  ", node.properties["  "]!!, issues)

        assertEquals(1, issues.size)
        assertEquals("missing_property_name", issues.first().code)
    }

    @Test
    fun `pass when the property id is a valid name`() {
        val node = Node(
            labels = Labels(identifier = "Person"),
            properties = mutableMapOf("email" to Property())
        )
        val issues = mutableListOf<Issue>()

        validator.validateProperty(model, "n:1", node, "email", node.properties["email"]!!, issues)

        assertTrue(issues.isEmpty())
    }
}
