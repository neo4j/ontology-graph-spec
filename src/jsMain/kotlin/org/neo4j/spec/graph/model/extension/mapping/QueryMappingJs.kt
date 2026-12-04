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
import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.extension.custom.toCustomClass
import org.neo4j.spec.graph.model.extension.custom.toCustomJs
import org.neo4j.spec.graph.model.jso
@JsExport
@JsPlainObject
external interface QueryMappingJs : MappingJs {
    override val type: String
    var table: String
    var query: String
    var dependsOn: String
    var id: String
    val custom: Record<String, Any>
}

fun queryMappingJs(
    table: String,
    query: String,
    dependsOn: String = "",
    id: String = "",
    custom: Record<String, Any> = emptyRecord()
): QueryMappingJs = jso {
    this.type = MappingType.QUERY
    this.table = table
    this.query = query
    this.dependsOn = dependsOn
    this.id = id
    this.custom = custom
}

fun QueryMapping.toJs() = queryMappingJs(
    table = table,
    query = query,
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomJs()
)

fun QueryMappingJs.toClass() = QueryMapping(
    table = table,
    query = query,
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomClass()
)
