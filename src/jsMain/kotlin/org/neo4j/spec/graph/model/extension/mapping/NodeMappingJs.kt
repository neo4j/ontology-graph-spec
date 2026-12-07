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
package org.neo4j.spec.graph.model.extension.mapping

import js.objects.Record
import js.objects.toRecord
import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.associateBy
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.extension.custom.toCustomClass
import org.neo4j.spec.graph.model.extension.custom.toCustomJs
import org.neo4j.spec.graph.model.jso
@JsExport
@JsPlainObject
external interface NodeMappingJs : MappingJs {
    override val type: String
    var node: String
    var table: String
    val properties: Record<String, PropertyMappingJs>
    var mode: String
    var matchLabel: String?
    var identifyingProperties: Array<String>
    var identifyingColumns: Array<String>

    @Deprecated("Use identifyingProperties")
    var key: Array<String>
    var dependsOn: String
    var id: String
    val custom: Record<String, Any>
}

@Suppress("DEPRECATION")
fun nodeMappingJs(
    node: String,
    table: String,
    properties: Record<String, PropertyMappingJs>,
    mode: String,
    matchLabel: String?,
    identifyingProperties: Array<String>,
    identifyingColumns: Array<String> = emptyArray(),
    key: Array<String> = emptyArray(),
    dependsOn: String = "",
    id: String = "",
    custom: Record<String, Any> = emptyRecord()
): NodeMappingJs = jso {
    this.type = MappingType.NODE
    this.node = node
    this.table = table
    this.properties = properties
    this.mode = mode
    this.matchLabel = matchLabel
    this.identifyingProperties = identifyingProperties
    this.identifyingColumns = identifyingColumns
    this.key = key
    this.dependsOn = dependsOn
    this.id = id
    this.custom = custom
}

@Suppress("DEPRECATION")
fun NodeMapping.toJs() = nodeMappingJs(
    node = node,
    table = table,
    properties = properties.map { it.key to it.value.toJs() }.toMap().toRecord(),
    mode = mode.name,
    matchLabel = matchLabel,
    identifyingProperties = identifyingProperties.toTypedArray(),
    identifyingColumns = identifyingColumns.toTypedArray(),
    key = key.toTypedArray(),
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomJs()
)

@Suppress("DEPRECATION")
fun NodeMappingJs.toClass() = NodeMapping(
    node = node,
    table = table,
    properties = properties.associateBy { _, value -> value.toClass() },
    mode = MappingMode.valueOf(mode),
    matchLabel = matchLabel,
    identifyingProperties = identifyingProperties.toMutableList(),
    identifyingColumns = identifyingColumns.toMutableList(),
    key = key.toMutableList(),
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomClass()
)
