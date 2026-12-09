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
package org.neo4j.spec.graph.validate.tool

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.extension.GraphModelExtensions
import org.neo4j.spec.graph.model.extension.tool.Tool
import org.neo4j.spec.graph.model.extension.tool.ToolParameter
import org.neo4j.spec.graph.model.extension.tool.ToolType
import org.neo4j.spec.graph.model.node.Labels
import org.neo4j.spec.graph.model.node.Node
import org.neo4j.spec.graph.model.node.extension.NodeExtensions
import org.neo4j.spec.graph.model.relationship.Relationship
import org.neo4j.spec.graph.model.relationship.RelationshipTarget
import org.neo4j.spec.graph.model.relationship.extension.RelationshipExtensions
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.length.StringLength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToolValidationsTest {

    private fun tool(
        parameters: Map<String, ToolParameter> = emptyMap(),
        name: String = "Name",
        description: String = "d"
    ) = Tool(ToolType.CANONICAL_READ_QUERY, name, description, "RETURN 1", parameters.toMutableMap())

    private fun run(validation: org.neo4j.spec.graph.validate.Validation, model: GraphModel): List<Issue> =
        mutableListOf<Issue>().also { validation.validate(model, it) }

    private fun model(
        root: Map<String, Tool> = emptyMap(),
        node: Map<String, Tool> = emptyMap(),
        relationship: Map<String, Tool> = emptyMap()
    ) = GraphModel(
        version = "1",
        id = "test",
        nodes = mutableMapOf(
            "a/b" to Node(labels = Labels(identifier = "A"), extensions = NodeExtensions(tools = node.toMutableMap()))
        ),
        relationships = mutableMapOf(
            "r" to Relationship(
                type = "R",
                from = RelationshipTarget(node = "a/b"),
                to = RelationshipTarget(node = "a/b"),
                extensions = RelationshipExtensions(tools = relationship.toMutableMap())
            )
        ),
        extensions = GraphModelExtensions(tools = root.toMutableMap())
    )

    @Test
    fun `valid ids pass`() {
        val m = model(root = mapOf("a" to tool(), "A_b-9" to tool(), "x".repeat(64) to tool()))
        assertTrue(run(ToolIdFormat, m).isEmpty())
    }

    @Test
    fun `invalid ids are reported at root node and relationship`() {
        val m = model(
            root = mapOf("has space" to tool()),
            node = mapOf("a.b" to tool()),
            relationship = mapOf("x".repeat(65) to tool(), "" to tool(), "é" to tool())
        )
        val issues = run(ToolIdFormat, m)
        assertEquals(5, issues.size)
        assertTrue(issues.all { it.code == "invalid_tool_id" })
        val byPath = issues.associateBy { it.path }
        assertEquals("has space", byPath["/extensions/tools/has space"]!!.details["value"])
        assertEquals("a.b", byPath["/nodes/a~1b/extensions/tools/a.b"]!!.details["value"])
        assertTrue("/relationships/r/extensions/tools/" in byPath)
        assertTrue("/relationships/r/extensions/tools/é" in byPath)
    }

    @Test
    fun `string length covers tool name and description`() {
        val m = model(
            root = mapOf("t" to tool(name = "n".repeat(257), description = "d".repeat(1025))),
            relationship = mapOf("u" to tool(name = "n".repeat(256), description = "d".repeat(1024)))
        )
        val issues = run(StringLength, m)
        assertEquals(
            setOf(
                "name_too_long" to "/extensions/tools/t/name",
                "description_too_long" to "/extensions/tools/t/description"
            ),
            issues.map { it.code to it.path }.toSet()
        )
    }
}
