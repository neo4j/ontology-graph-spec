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
package org.neo4j.spec.graph.model.node.extension

import js.objects.Record
import js.objects.toRecord
import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.associateBy
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.extension.custom.toCustomClass
import org.neo4j.spec.graph.model.extension.custom.toCustomJs
import org.neo4j.spec.graph.model.extension.tool.ToolJs
import org.neo4j.spec.graph.model.extension.tool.toClass
import org.neo4j.spec.graph.model.extension.tool.toJs
import org.neo4j.spec.graph.model.jso
import org.neo4j.spec.graph.model.node.toClass
import org.neo4j.spec.graph.model.node.toJs

@JsExport
@JsPlainObject
external interface NodeExtensionsJs {
    val custom: Record<String, Any>
    val indexes: Record<String, NodeIndexJs>
    var display: NodeDisplayJs?
    val tools: Record<String, ToolJs>
}

fun nodeExtensionsJs(
    custom: Record<String, Any> = emptyRecord(),
    indexes: Record<String, NodeIndexJs> = emptyRecord(),
    display: NodeDisplayJs? = null,
    tools: Record<String, ToolJs> = emptyRecord()
): NodeExtensionsJs = jso {
    this.custom = custom
    this.indexes = indexes
    this.display = display
    this.tools = tools
}

fun NodeExtensions.toJs() = nodeExtensionsJs(
    custom = custom.toCustomJs(),
    indexes = indexes.mapValues { (_, index) -> index.toJs() }.toRecord(),
    display = display?.toJs(),
    tools = tools.mapValues { (_, tool) -> tool.toJs() }.toRecord()
)

fun NodeExtensionsJs.toClass(): NodeExtensions = NodeExtensions(
    custom = custom.toCustomClass(),
    indexes = indexes.associateBy { _, value -> value.toClass() },
    display = display?.toClass(),
    tools = tools.associateBy { _, tool -> tool.toClass() }
)
