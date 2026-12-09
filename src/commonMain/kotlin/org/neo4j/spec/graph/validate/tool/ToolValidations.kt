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
import org.neo4j.spec.graph.model.extension.tool.Tool
import org.neo4j.spec.graph.model.extension.tool.ToolId
import org.neo4j.spec.graph.model.property.Neo4jType
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * A tool id is 1 to 64 ASCII letters, digits, underscores or hyphens.
 */
object ToolIdFormat : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        forEachTool(model) { path, id, _ ->
            if (!ToolId.isValid(id)) {
                issues.add(
                    Issue(
                        code = "invalid_tool_id",
                        message = "The tool id '$id' at '${jsonPointerOf(
                            *path
                        )}' must be 1 to 64 letters, digits, underscores or hyphens",
                        path = jsonPointerOf(*path),
                        details = mapOf("value" to id)
                    )
                )
            }
        }
    }
}

private val SUPPORTED_TYPES = setOf(
    Neo4jType.STRING,
    Neo4jType.INTEGER,
    Neo4jType.FLOAT,
    Neo4jType.BOOLEAN,
    Neo4jType.LIST_STRING,
    Neo4jType.LIST_INTEGER,
    Neo4jType.LIST_FLOAT,
    Neo4jType.LIST_BOOLEAN
)

/**
 * A tool parameter is a string, integer, float or boolean, or a list of one of those.
 */
object ToolParameterType : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        forEachTool(model) { path, _, tool ->
            for ((name, parameter) in tool.parameters) {
                if (parameter.type !in SUPPORTED_TYPES) {
                    val pointer = jsonPointerOf(*path, "parameters", name, "type")
                    val token = Neo4jType.toString(parameter.type)
                    issues.add(
                        Issue(
                            code = "invalid_tool_parameter_type",
                            message = "The tool parameter type '$token' at '$pointer' isn't supported, " +
                                "use STRING, INTEGER, FLOAT, BOOLEAN or a list of one of those",
                            path = pointer,
                            details = mapOf("value" to token)
                        )
                    )
                }
            }
        }
    }
}

/** Calls [action] with the path, id and tool of every tool on the model, its nodes and its relationships. */
internal fun forEachTool(model: GraphModel, action: (path: Array<Any>, id: String, tool: Tool) -> Unit) {
    for ((id, tool) in model.extensions.tools) action(arrayOf("extensions", "tools", id), id, tool)
    for ((nodeId, node) in model.nodes) {
        for ((id, tool) in node.extensions.tools) action(arrayOf("nodes", nodeId, "extensions", "tools", id), id, tool)
    }
    for ((relationshipId, relationship) in model.relationships) {
        for ((id, tool) in relationship.extensions.tools) {
            action(arrayOf("relationships", relationshipId, "extensions", "tools", id), id, tool)
        }
    }
}
