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

import js.objects.Record
import js.objects.toRecord
import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.associateBy
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.jso

@JsExport
@JsPlainObject
external interface ToolJs {
    var type: String
    var name: String
    var description: String
    var query: String
    val parameters: Record<String, ToolParameterJs>
}

fun toolJs(
    type: String,
    name: String,
    description: String,
    query: String,
    parameters: Record<String, ToolParameterJs> = emptyRecord()
): ToolJs = jso {
    this.type = type
    this.name = name
    this.description = description
    this.query = query
    this.parameters = parameters
}

fun Tool.toJs() = toolJs(
    type = type.name,
    name = name,
    description = description,
    query = query,
    parameters = parameters.mapValues { (_, parameter) -> parameter.toJs() }.toRecord()
)

fun ToolJs.toClass() = Tool(
    type = ToolType.valueOf(type),
    name = name,
    description = description,
    query = query,
    parameters = parameters.associateBy { name, parameter -> parameter.toClass(name) }
)
