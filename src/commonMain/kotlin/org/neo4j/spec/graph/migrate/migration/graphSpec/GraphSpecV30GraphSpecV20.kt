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
 * The reverse of [GraphSpecV20GraphSpecV30]: the format is otherwise unchanged, but 2.0.0 has no `LIST<UUID>` property
 * type, so it becomes `LIST<STRING>` (lossy, as a UUID is written as a string) in property `type` and in the
 * `suggested` and `supported` types of data source table columns. After mapping, `supported` is deduplicated keeping
 * the first occurrence.
 */
class GraphSpecV30GraphSpecV20 :
    Migration(fromType = Type.GRAPH_SPEC, from = Version.V3_0, toType = Type.GRAPH_SPEC, to = Version.V2_0) {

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
            val type = map(literal.string)
            if (!seen.add(type)) {
                iterator.remove()
            } else if (type != literal.string) {
                iterator.set(SchemaLiteral(type, literal.identifier, literal.isString))
            }
        }
    }

    private fun migrateType(map: SchemaMap, key: String) {
        val literal = map.literalOrNull(key) ?: return
        val type = map(literal.string)
        if (type != literal.string) map[key] = type
    }

    private fun map(type: String): String = if (type == "LIST<UUID>") "LIST<STRING>" else type
}
