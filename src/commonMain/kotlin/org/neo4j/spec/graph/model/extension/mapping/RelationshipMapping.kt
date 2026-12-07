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

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.neo4j.spec.graph.model.extension.CustomExtensions
import org.neo4j.spec.graph.model.extension.custom.CustomMapSerializer
import org.neo4j.spec.graph.schema.Description
import org.neo4j.spec.graph.schema.SchemaDeprecated
import kotlin.js.JsExport
import kotlin.jvm.JvmOverloads

@JsExport
@Serializable
@SerialName(MappingType.RELATIONSHIP)
@Description("Maps rows of a table to relationships.")
data class RelationshipMapping @JvmOverloads constructor(
    @Description("Id of the relationship being mapped.")
    var relationship: String,
    @Description("Id of the source table.")
    var table: String,
    @SerialName("from_node_identifier")
    @Description("How the start node of the relationship is matched, one entry per identifying property or column.")
    val fromNodeIdentifier: MutableList<IdentifierMapping> = mutableListOf(),
    @SerialName("to_node_identifier")
    @Description("How the end node of the relationship is matched, one entry per identifying property or column.")
    val toNodeIdentifier: MutableList<IdentifierMapping> = mutableListOf(),
    @SerialName("match_label")
    @Description("Label used to match existing relationships.")
    var matchLabel: String? = null,
    @Description("Mappings from property ids to source columns.")
    val properties: MutableMap<String, PropertyMapping> = mutableMapOf(),
    @Description("Whether relationships are merged with existing relationships or always created.")
    var mode: MappingMode = MappingMode.MERGE,
    @SerialName("identifying_properties")
    @Description(
        "Ids of the properties which identify a relationship. Only one of identifying_properties and " +
            "identifying_columns is used across the mappings of a model."
    )
    val identifyingProperties: MutableList<String> = mutableListOf(),
    @SerialName("identifying_columns")
    @Description(
        "Names of the source columns which identify a relationship, which don't need to be mapped to a property. " +
            "Only one of identifying_properties and identifying_columns is used across the mappings of a model."
    )
    val identifyingColumns: MutableList<String> = mutableListOf(),
    @SerialName("from_node")
    @Deprecated("Use fromNodeIdentifier, 1.2.0 documents are migrated to it.")
    @SchemaDeprecated
    @Description("Use from_node_identifier instead. How the start node of the relationship is matched.")
    val fromNode: TargetMapping? = null,
    @SerialName("to_node")
    @Deprecated("Use toNodeIdentifier, 1.2.0 documents are migrated to it.")
    @SchemaDeprecated
    @Description("Use to_node_identifier instead. How the end node of the relationship is matched.")
    val toNode: TargetMapping? = null,
    @Deprecated("Use identifyingProperties, 1.2.0 documents are migrated to it.")
    @SchemaDeprecated
    @Description("Use identifying_properties instead. Ids of the properties which identify a relationship.")
    val key: MutableList<String> = mutableListOf(),
    @SerialName("depends_on")
    @Description(
        "Id of another mapping in the same list which must be imported before this one. " +
            "Empty when there is no dependency."
    )
    var dependsOn: String = "",
    @Description(
        "Optional id of this mapping, so other mappings in the same list can reference it in depends_on."
    )
    var id: String = "",
    @Description("User-defined arbitrary data.")
    @Serializable(with = CustomMapSerializer::class)
    override val custom: MutableMap<String, Any> = mutableMapOf()
) : Mapping,
    CustomExtensions
