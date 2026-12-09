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
package org.neo4j.spec.graph.schema

import java.io.File
import kotlinx.schema.generator.json.JsonSchemaConfig
import kotlinx.schema.generator.json.serialization.SerializationClassJsonSchemaGenerator
import kotlinx.schema.generator.json.serialization.SerializationClassSchemaIntrospector
import kotlinx.schema.json.encodeToString
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.Version

/**
 * Output is plain JSON Schema draft 2020-12: nullability is expressed with `"type": [..., "null"]` rather than
 * OpenAPI's `nullable`, and polymorphic subtypes are told apart by their `type` const rather than `discriminator`.
 * Definitions keep their short serial names and are namespaced by the absolute schema url in `$id`.
 */
fun main(args: Array<String>) {
    val out =
        File(args.firstOrNull()?.takeIf { it.isNotEmpty() } ?: "ontology-graph-spec.schema.json").absoluteFile
    out.parentFile?.mkdirs()
    val json = Json { prettyPrint = true }
    val generator =
        SerializationClassJsonSchemaGenerator(
            introspectorConfig =
                SerializationClassSchemaIntrospector.Config(
                    descriptionExtractor = { annotations -> annotations.filterIsInstance<Description>().firstOrNull()?.value }
                ),
            jsonSchemaConfig = JsonSchemaConfig.Default
        )
    val schema = json.parseToJsonElement(generator.generateSchema(GraphModel.serializer().descriptor).encodeToString(json)).jsonObject
    val deprecated = deprecatedProperties(GraphModel.serializer().descriptor)
    val keyPatterns = keyPatterns(GraphModel.serializer().descriptor)
    out.writeText(
        json.encodeToString(
            JsonElement.serializer(),
            withId(withKeyPatterns(withDeprecated(schema, deprecated), keyPatterns), Version.schemaUrl(Version.LATEST))
        )
    )
}

/**
 * Definition name to the names of its properties marked [SchemaDeprecated], found by walking the descriptor tree.
 */
@OptIn(ExperimentalSerializationApi::class)
private fun deprecatedProperties(root: SerialDescriptor): Map<String, Set<String>> {
    val found = mutableMapOf<String, MutableSet<String>>()
    val seen = mutableSetOf<SerialDescriptor>()
    fun visit(descriptor: SerialDescriptor) {
        if (!seen.add(descriptor)) return
        for (i in 0 until descriptor.elementsCount) {
            if (descriptor.getElementAnnotations(i).any { it is SchemaDeprecated }) {
                found.getOrPut(descriptor.serialName.removeSuffix("?")) { mutableSetOf() }.add(descriptor.getElementName(i))
            }
        }
        descriptor.elementDescriptors.forEach(::visit)
    }
    visit(root)
    return found
}

/**
 * Definition name to its map properties marked [SchemaKeyPattern], by property name, found by walking the descriptor tree.
 */
@OptIn(ExperimentalSerializationApi::class)
private fun keyPatterns(root: SerialDescriptor): Map<String, Map<String, String>> {
    val found = mutableMapOf<String, MutableMap<String, String>>()
    val seen = mutableSetOf<SerialDescriptor>()
    fun visit(descriptor: SerialDescriptor) {
        if (!seen.add(descriptor)) return
        for (i in 0 until descriptor.elementsCount) {
            descriptor.getElementAnnotations(i).filterIsInstance<SchemaKeyPattern>().firstOrNull()?.let {
                found.getOrPut(descriptor.serialName.removeSuffix("?")) { mutableMapOf() }[descriptor.getElementName(i)] = it.pattern
            }
        }
        descriptor.elementDescriptors.forEach(::visit)
    }
    visit(root)
    return found
}

/**
 * Adds `"propertyNames": {"pattern": ...}` to each map property marked [SchemaKeyPattern] in `$defs`.
 */
private fun withKeyPatterns(schema: JsonObject, patterns: Map<String, Map<String, String>>): JsonObject {
    val defs = schema["\$defs"]?.jsonObject ?: return schema
    val updated = JsonObject(
        defs.mapValues { (name, def) ->
            val byProperty = patterns[name] ?: return@mapValues def
            val properties = def.jsonObject["properties"]?.jsonObject ?: return@mapValues def
            JsonObject(
                def.jsonObject + (
                    "properties" to JsonObject(
                        properties.mapValues { (property, value) ->
                            val pattern = byProperty[property] ?: return@mapValues value
                            val names = JsonObject(mapOf("pattern" to JsonPrimitive(pattern)))
                            JsonObject(value.jsonObject + ("propertyNames" to names))
                        }
                    )
                    )
            )
        }
    )
    return JsonObject(schema + ("\$defs" to updated))
}

/**
 * Adds `"deprecated": true` to each deprecated property in `$defs`.
 */
private fun withDeprecated(schema: JsonObject, deprecated: Map<String, Set<String>>): JsonObject {
    val defs = schema["\$defs"]?.jsonObject ?: return schema
    val updated = JsonObject(
        defs.mapValues { (name, def) ->
            val names = deprecated[name] ?: return@mapValues def
            val properties = def.jsonObject["properties"]?.jsonObject ?: return@mapValues def
            JsonObject(
                def.jsonObject + (
                    "properties" to JsonObject(
                        properties.mapValues { (property, value) ->
                            if (property in names) JsonObject(value.jsonObject + ("deprecated" to JsonPrimitive(true))) else value
                        }
                    )
                    )
            )
        }
    )
    return JsonObject(schema + ("\$defs" to updated))
}

/**
 * Replaces the generated `$id` (the serial name) with the absolute schema url, keeping the name as the `title`.
 */
private fun withId(schema: JsonObject, id: String): JsonObject = buildJsonObject {
    schema.forEach { (key, value) ->
        if (key == "\$id") {
            put(key, JsonPrimitive(id))
            put("title", value)
        } else {
            put(key, value)
        }
    }
}
