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

/**
 * Replaces the types removed in 3.0.0 with the closest remaining type, in property `type` and in the `suggested` and
 * `supported` types of data source table columns.
 *
 * `FLOAT32` becomes `FLOAT`, `INTEGER8`, `INTEGER16` and `INTEGER32` become `INTEGER`, their `LIST<...>` forms become
 * the matching `LIST<...>` of the replacement, and `LIST<ANY>` becomes `ANY`. `VECTOR<...>` types are unchanged. After
 * mapping, `supported` is deduplicated keeping the first occurrence.
 */
class GraphSpecV20GraphSpecV30 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V2_0, toType = Type.GRAPH_SPEC, to = Version.V3_0) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        migrateEntities(schema, "nodes")
        migrateEntities(schema, "relationships")
        val tables = schema.mapOrNull("extensions")?.mapOrNull("data_source_tables") ?: return schema
        for (table in tables.content.values) {
            val columns = (table as? SchemaMap)?.listOrNull("columns") ?: continue
            for (column in columns.content) {
                if (column is SchemaMap) migrateColumn(column)
            }
        }
        return schema
    }

    private fun migrateEntities(schema: SchemaMap, entityType: String) {
        val entities = schema.mapOrNull(entityType) ?: return
        for (entity in entities.content.values) {
            val properties = (entity as? SchemaMap)?.mapOrNull("properties") ?: continue
            for (property in properties.content.values) {
                if (property is SchemaMap) migrateType(property, "type")
            }
        }
    }

    private fun migrateColumn(column: SchemaMap) {
        migrateType(column, "suggested")
        val supported = column.listOrNull("supported") ?: return
        val seen = mutableSetOf<String>()
        val iterator = supported.content.listIterator()
        while (iterator.hasNext()) {
            val literal = iterator.next() as? SchemaLiteral ?: continue
            val type = graphSpecV3Type(literal.string)
            if (!seen.add(type)) {
                iterator.remove()
            } else if (type != literal.string) {
                iterator.set(SchemaLiteral(type, literal.identifier, literal.isString))
            }
        }
    }

    private fun migrateType(map: SchemaMap, key: String) {
        val literal = map.literalOrNull(key) ?: return
        val type = graphSpecV3Type(literal.string)
        if (type != literal.string) map[key] = type
    }
}

internal fun graphSpecV3Type(type: String): String = when (type) {
    "FLOAT32" -> "FLOAT"
    "LIST<FLOAT32>" -> "LIST<FLOAT>"
    "INTEGER8", "INTEGER16", "INTEGER32" -> "INTEGER"
    "LIST<INTEGER8>", "LIST<INTEGER16>", "LIST<INTEGER32>" -> "LIST<INTEGER>"
    "LIST<ANY>" -> "ANY"
    else -> type
}
