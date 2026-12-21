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
package org.neo4j.spec.graph.migrate.migration.graphSpec

import org.neo4j.spec.graph.codec.schema.SchemaLiteral
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.migrate.Migration
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.validate.length.StringLength

class GraphSpecV31GraphSpecV30 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V3_1, toType = Type.GRAPH_SPEC, to = Version.V3_0) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        truncateEntities(schema, "nodes")
        truncateEntities(schema, "relationships")
        truncateTools(schema.mapOrNull("extensions"))
        return schema
    }

    private fun truncateEntities(schema: SchemaMap, entityType: String) {
        val entities = schema.mapOrNull(entityType) ?: return
        for (entity in entities.content.values) {
            val map = entity as? SchemaMap ?: continue
            truncateDescription(map)
            truncateTools(map.mapOrNull("extensions"))
            val properties = map.mapOrNull("properties") ?: continue
            for (property in properties.content.values) {
                (property as? SchemaMap)?.let(::truncateDescription)
            }
        }
    }

    private fun truncateTools(extensions: SchemaMap?) {
        val tools = extensions?.mapOrNull("tools") ?: return
        for (tool in tools.content.values) {
            (tool as? SchemaMap)?.let(::truncateDescription)
        }
    }

    private fun truncateDescription(map: SchemaMap) {
        val literal = map.literalOrNull("description") ?: return
        val truncated = truncateCodePoints(literal.string, StringLength.LEGACY_DESCRIPTION_LENGTH)
        if (truncated != literal.string) {
            map["description"] = SchemaLiteral(truncated, literal.identifier, literal.isString)
        }
    }

    private fun truncateCodePoints(value: String, max: Int): String {
        var count = 0
        var end = 0
        while (end < value.length && count < max) {
            end +=
                if (value[end].isHighSurrogate() && end + 1 < value.length && value[end + 1].isLowSurrogate()) 2 else 1
            count++
        }
        return value.substring(0, end)
    }
}
