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

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.neo4j.spec.graph.schema.Description
import kotlin.js.JsExport
import kotlin.jvm.JvmOverloads

@JsExport
@Serializable
@SerialName("Tool")
@Description("A named query that can be run against the graph. Descriptive only, nothing in the format executes it.")
data class Tool @JvmOverloads constructor(
    @Description("Type of the tool.")
    var type: ToolType,
    @Description("Display name of the tool.")
    var name: String,
    @Description("Description of what the tool does.")
    var description: String,
    @Description("The Cypher query the tool runs.")
    var query: String,
    @Description("Parameters of the query keyed by parameter name.")
    val parameters: MutableMap<String, ToolParameter> = mutableMapOf()
)
