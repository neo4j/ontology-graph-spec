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

import kotlinx.js.JsPlainObject
import org.neo4j.spec.graph.model.jso
@JsExport
@JsPlainObject
external interface IdentifierMappingJs {
    var nodeProperty: String?
    var nodeColumn: String?
    var relationshipColumn: String
}

fun identifierMappingJs(
    nodeProperty: String? = null,
    nodeColumn: String? = null,
    relationshipColumn: String
): IdentifierMappingJs = jso {
    this.nodeProperty = nodeProperty
    this.nodeColumn = nodeColumn
    this.relationshipColumn = relationshipColumn
}

fun IdentifierMapping.toJs() = identifierMappingJs(nodeProperty, nodeColumn, relationshipColumn)

fun IdentifierMappingJs.toClass() = IdentifierMapping(nodeProperty, nodeColumn, relationshipColumn)
