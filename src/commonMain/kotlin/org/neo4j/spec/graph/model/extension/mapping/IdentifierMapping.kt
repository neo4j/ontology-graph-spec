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
import org.neo4j.spec.graph.schema.Description
import kotlin.js.JsExport
import kotlin.jvm.JvmOverloads

@JsExport
@Serializable
@SerialName("IdentifierMapping")
@Description(
    "Matches a node at one end of a mapped relationship, by one of its identifying properties or columns, " +
        "to a column of the relationship's table. Exactly one of node_property and node_column is set."
)
data class IdentifierMapping @JvmOverloads constructor(
    @SerialName("node_property")
    @Description("Id of an identifying property of the node.")
    var nodeProperty: String? = null,
    @SerialName("node_column")
    @Description("Name of an identifying column of the node's table.")
    var nodeColumn: String? = null,
    @SerialName("relationship_column")
    @Description("Name of the column of the relationship's table holding the node's value.")
    var relationshipColumn: String
)
