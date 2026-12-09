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
import kotlin.jvm.JvmStatic

@JsExport
@Serializable
@SerialName("ToolParameterType")
@Description("The type of a tool parameter, a subset of the Neo4j property types.")
enum class ToolParameterType {
    STRING,
    INTEGER,
    FLOAT,
    BOOLEAN,

    @SerialName("LIST<STRING>")
    LIST_STRING,

    @SerialName("LIST<INTEGER>")
    LIST_INTEGER,

    @SerialName("LIST<FLOAT>")
    LIST_FLOAT,

    @SerialName("LIST<BOOLEAN>")
    LIST_BOOLEAN;

    companion object {
        // Kept outside the enum entries so the JS union conversion still works, see Neo4jType
        @JvmStatic
        fun fromString(string: String): ToolParameterType? = entries.firstOrNull { toString(it) == string }

        @JvmStatic
        fun toString(type: ToolParameterType): String = when (type) {
            STRING -> "STRING"
            INTEGER -> "INTEGER"
            FLOAT -> "FLOAT"
            BOOLEAN -> "BOOLEAN"
            LIST_STRING -> "LIST<STRING>"
            LIST_INTEGER -> "LIST<INTEGER>"
            LIST_FLOAT -> "LIST<FLOAT>"
            LIST_BOOLEAN -> "LIST<BOOLEAN>"
        }
    }
}
