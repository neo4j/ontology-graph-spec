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
package org.neo4j.spec.graph.model.relationship.extension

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
import org.neo4j.spec.graph.model.relationship.toClass
import org.neo4j.spec.graph.model.relationship.toJs

@JsExport
@JsPlainObject
external interface RelationshipExtensionsJs {
    val custom: Record<String, Any>
    val indexes: Record<String, RelationshipIndexJs>
    val tools: Record<String, ToolJs>
}

fun relationshipExtensionsJs(
    custom: Record<String, Any> = emptyRecord(),
    indexes: Record<String, RelationshipIndexJs> = emptyRecord(),
    tools: Record<String, ToolJs> = emptyRecord()
): RelationshipExtensionsJs = jso {
    this.custom = custom
    this.indexes = indexes
    this.tools = tools
}

fun RelationshipExtensions.toJs() = relationshipExtensionsJs(
    custom = custom.toCustomJs(),
    indexes = indexes.mapValues { (_, index) -> index.toJs() }.toRecord(),
    tools = tools.mapValues { (_, tool) -> tool.toJs() }.toRecord()
)

fun RelationshipExtensionsJs.toClass(): RelationshipExtensions = RelationshipExtensions(
    custom = custom.toCustomClass(),
    indexes = indexes.associateBy { _, value -> value.toClass() },
    tools = tools.associateBy { _, tool -> tool.toClass() }
)
