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
package org.neo4j.spec.graph.validate.mapping

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.extension.mapping.Mapping
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf

/**
 * Columns a mapping identifies rows by are columns of the table they are read from: the `identifying_columns` and
 * the `relationship_column` of node identifiers are in the mapping's table, and a `node_column` is in the table of
 * each mapping of the end node in the same list. Tables which aren't declared in `data_source_tables` are skipped.
 */
object MappingColumns : Validation {
    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        for ((listId, mappings) in model.extensions.dataSourceMappings) {
            for ((index, mapping) in mappings.withIndex()) {
                val base = arrayOf<Any>("extensions", "data_source_mappings", listId, index)
                when (mapping) {
                    is NodeMapping -> identifyingColumns(model, mapping.table, mapping.identifyingColumns, base, issues)
                    is RelationshipMapping -> validateRelationship(model, mappings, mapping, base, issues)
                    else -> {}
                }
            }
        }
    }

    private fun identifyingColumns(
        model: GraphModel,
        table: String,
        columns: List<String>,
        base: Array<Any>,
        issues: MutableList<Issue>
    ) {
        for ((i, column) in columns.withIndex()) {
            check(model, table, column, arrayOf<Any>(*base, "identifying_columns", i), issues)
        }
    }

    private fun validateRelationship(
        model: GraphModel,
        mappings: List<Mapping>,
        mapping: RelationshipMapping,
        base: Array<Any>,
        issues: MutableList<Issue>
    ) {
        identifyingColumns(model, mapping.table, mapping.identifyingColumns, base, issues)
        val relationship = model.relationships[mapping.relationship]
        val ends = listOf(
            Triple("from_node_identifier", mapping.fromNodeIdentifier, relationship?.from?.node),
            Triple("to_node_identifier", mapping.toNodeIdentifier, relationship?.to?.node)
        )
        for ((field, identifiers, nodeId) in ends) {
            val nodeTables = mappings.filterIsInstance<NodeMapping>().filter {
                it.node == nodeId
            }.map { it.table }.distinct()
            for ((i, identifier) in identifiers.withIndex()) {
                val path = arrayOf<Any>(*base, field, i)
                check(
                    model,
                    mapping.table,
                    identifier.relationshipColumn,
                    arrayOf<Any>(*path, "relationship_column"),
                    issues
                )
                val nodeColumn = identifier.nodeColumn ?: continue
                for (table in nodeTables) {
                    check(model, table, nodeColumn, arrayOf<Any>(*path, "node_column"), issues)
                }
            }
        }
    }

    private fun check(
        model: GraphModel,
        tableId: String,
        column: String,
        path: Array<Any>,
        issues: MutableList<Issue>
    ) {
        val table = model.extensions.dataSourceTables[tableId] ?: return
        if (table.columns.any { it.name == column }) return
        issues.add(
            Issue(
                code = "unknown_mapping_column",
                message = "Column '$column' is not a column of table '$tableId'",
                path = jsonPointerOf(*path),
                details = mapOf("table" to tableId, "column" to column)
            )
        )
    }
}
