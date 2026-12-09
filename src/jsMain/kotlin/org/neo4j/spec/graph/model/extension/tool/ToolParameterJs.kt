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
package org.neo4j.spec.graph.model.extension.tool

import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.jso
import org.neo4j.spec.graph.model.property.Neo4jType

@JsExport
@JsPlainObject
external interface ToolParameterJs {
    var type: String
    var description: String
}

fun toolParameterJs(type: String, description: String = ""): ToolParameterJs = jso {
    this.type = type
    this.description = description
}

fun ToolParameter.toJs() = toolParameterJs(
    type = Neo4jType.toString(type),
    description = description
)

fun ToolParameterJs.toClass(name: String) = ToolParameter(
    type = Neo4jType.fromString(type) ?: error("Invalid neo4j type '$type' for tool parameter '$name'"),
    description = description
)
