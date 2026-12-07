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
package org.neo4j.spec.graph.bridge

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.json.Json
import org.neo4j.spec.graph.GraphSpec
import org.neo4j.spec.graph.codec.format.JsonFormat
import org.neo4j.spec.graph.model.extension.mapping.MappingIdentification
import kotlin.experimental.ExperimentalNativeApi

private val graphSpec = GraphSpec {
    format(
        JsonFormat(
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                prettyPrint = false
            }
        )
    )
}

@OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
@CName("convert_mapping_identification")
fun convertMappingIdentification(
    inputJson: CPointer<ByteVar>?,
    target: CPointer<ByteVar>?,
    outputBuffer: CPointer<ByteVar>?,
    bufferSize: Int
) = invokeBridge(
    inputJson,
    target,
    outputBuffer = outputBuffer,
    bufferSize = bufferSize
) { input -> convertMappingIdentificationContent(content = input[0], target = input[1]) }

internal fun convertMappingIdentificationContent(content: String, target: String): String {
    val identification = MappingIdentification.entries.firstOrNull { it.name.equals(target, ignoreCase = true) }
        ?: throw IllegalArgumentException("unknown mapping identification: $target")
    val model = graphSpec.decodeFromString(content)
    return graphSpec.encodeToString(model.convertMappingIdentification(identification))
}
