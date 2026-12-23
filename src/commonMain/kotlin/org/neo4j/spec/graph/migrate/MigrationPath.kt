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
package org.neo4j.spec.graph.migrate

import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.migrate.migration.dataModel.DataModelWrapper
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.model.VersionException

class MigrationPath(val migrations: Map<String, List<Migration>>) {

    fun migrate(schema: SchemaMap, type: String, targetVersion: String, targetType: String): SchemaMap {
        val source = sourceType(schema, type)
        val originalSchema = if (source == Type.GRAPH_SPEC) schema.stringOrNull("schema") else null
        val from = version(schema, source)
        val to = version(targetVersion, targetType)
        val path = findPath(from, to) ?: throw VersionException("Unsupported migration from $from to $to")
        var map = schema
        for (migration in path) {
            map = migration.migrate(map)
            stampVersion(map, migration)
        }
        if (originalSchema != null &&
            targetType == Type.GRAPH_SPEC &&
            originalSchema.contains(Version.SCHEMA_BASE) &&
            !Version.isReleasedSchemaUrl(originalSchema)
        ) {
            map["schema"] = originalSchema
        }
        return map
    }

    fun requiresMigration(version: String, type: String, targetVersion: String, targetType: String): Boolean =
        version(version, type) != version(targetVersion, targetType)

    private fun version(version: String, type: String): String {
        var semver = version.substringBefore('-').substringBefore('+')
        if (semver.count { it == '.' } > 1) {
            semver = "${semver.substringBeforeLast('.')}.0" // 3.0, 2.4 etc..
        }
        return "$type:$semver"
    }

    /**
     * Wrapped data models are also accepted as plain data models.
     */
    private fun sourceType(schema: SchemaMap, type: String): String =
        if (type == Type.DATA_MODEL && DataModelWrapper.isWrapped(schema)) Type.DATA_MODEL_WRAPPED else type

    /**
     * Graph specs identify their spec version via the `schema` url, wrapped data models by their inner data model,
     * whereas the legacy types use `version`.
     */
    private fun version(schema: SchemaMap, type: String): String {
        if (type == Type.GRAPH_SPEC) {
            val url = schema.stringOrNull("schema") ?: throw VersionException("Schema must be specified")
            return version(Version.parseSchemaVersion(url), type)
        }
        val versioned = if (type == Type.DATA_MODEL_WRAPPED) schema.map(DataModelWrapper.DATA_MODEL) else schema
        val version = versioned.stringOrNull("version") ?: throw VersionException("Version must be specified")
        return version(version, type)
    }

    private fun stampVersion(map: SchemaMap, migration: Migration) {
        when (migration.toType) {
            Type.GRAPH_SPEC -> map["schema"] = Version.schemaUrl(migration.to) // `version` belongs to the user
            // `version` belongs to the envelope
            Type.DATA_MODEL_WRAPPED -> map.map(DataModelWrapper.DATA_MODEL)["version"] = migration.to
            else -> map["version"] = migration.to
        }
    }

    /**
     * Basic breath first search to find a migration path between [to] and [from] versions
     */
    fun findPath(from: String, to: String): List<Migration>? {
        if (from == to) {
            return emptyList()
        }

        val frontier = mutableMapOf<String, Migration>()
        val visited = mutableSetOf(from)
        val stack = mutableListOf(from)

        while (!stack.isEmpty()) {
            val version = stack.removeFirst()
            for (migration in migrations[version] ?: continue) {
                if (visited.contains(migration.toKey)) {
                    continue
                }
                visited.add(migration.toKey)
                frontier[migration.toKey] = migration
                if (migration.toKey == to) {
                    return path(from, to, frontier)
                }
                stack.add(migration.toKey)
            }
        }
        return null
    }

    /**
     * Backtrace the path
     */
    private fun path(start: String, end: String, frontier: MutableMap<String, Migration>): List<Migration>? {
        val reversed = mutableListOf<Migration>()
        var cur = end
        while (cur != start) {
            val m = frontier[cur] ?: return null
            reversed.add(0, m)
            cur = m.fromKey
        }
        return reversed
    }
}
