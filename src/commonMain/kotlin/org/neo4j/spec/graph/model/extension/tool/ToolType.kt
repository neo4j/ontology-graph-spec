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
import org.neo4j.spec.graph.schema.Description
import kotlin.js.JsExport

@JsExport
@SerialName("ToolType")
@Description("The type of a tool.")
enum class ToolType {
    CANONICAL_READ_QUERY,
    CANONICAL_WRITE_QUERY
}
