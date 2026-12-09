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
external interface RelationshipMappingJs : MappingJs {
    override val type: String
    var relationship: String
    var table: String
    val fromNodeIdentifier: Array<IdentifierMappingJs>
    val toNodeIdentifier: Array<IdentifierMappingJs>
    val properties: Record<String, PropertyMappingJs>
    var mode: String
    var matchLabel: String?
    var identifyingProperties: Array<String>
    var identifyingColumns: Array<String>

    var dependsOn: String
    var id: String
    val custom: Record<String, Any>
}

fun relationshipMappingJs(
    relationship: String,
    table: String,
    fromNodeIdentifier: Array<IdentifierMappingJs>,
    toNodeIdentifier: Array<IdentifierMappingJs>,
    properties: Record<String, PropertyMappingJs>,
    mode: String,
    matchLabel: String?,
    identifyingProperties: Array<String>,
    identifyingColumns: Array<String> = emptyArray(),
    dependsOn: String = "",
    id: String = "",
    custom: Record<String, Any> = emptyRecord()
): RelationshipMappingJs = jso {
    this.type = MappingType.RELATIONSHIP
    this.relationship = relationship
    this.table = table
    this.fromNodeIdentifier = fromNodeIdentifier
    this.toNodeIdentifier = toNodeIdentifier
    this.properties = properties
    this.mode = mode
    this.matchLabel = matchLabel
    this.identifyingProperties = identifyingProperties
    this.identifyingColumns = identifyingColumns
    this.dependsOn = dependsOn
    this.id = id
    this.custom = custom
}

fun RelationshipMapping.toJs() = relationshipMappingJs(
    relationship = relationship,
    table = table,
    fromNodeIdentifier = fromNodeIdentifier.map { it.toJs() }.toTypedArray(),
    toNodeIdentifier = toNodeIdentifier.map { it.toJs() }.toTypedArray(),
    properties = properties.map { it.key to it.value.toJs() }.toMap().toRecord(),
    mode = mode.name,
    matchLabel = matchLabel,
    identifyingProperties = identifyingProperties.toTypedArray(),
    identifyingColumns = identifyingColumns.toTypedArray(),
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomJs()
)

fun RelationshipMappingJs.toClass() = RelationshipMapping(
    relationship = relationship,
    table = table,
    fromNodeIdentifier = fromNodeIdentifier.map { it.toClass() }.toMutableList(),
    toNodeIdentifier = toNodeIdentifier.map { it.toClass() }.toMutableList(),
    properties = properties.associateBy { _, value -> value.toClass() },
    mode = MappingMode.valueOf(mode),
    matchLabel = matchLabel,
    identifyingProperties = identifyingProperties.toMutableList(),
    identifyingColumns = identifyingColumns.toMutableList(),
    dependsOn = dependsOn,
    id = id,
    custom = custom.toCustomClass()
)
