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
