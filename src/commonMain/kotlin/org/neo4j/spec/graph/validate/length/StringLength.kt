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
package org.neo4j.spec.graph.validate.length

import org.neo4j.spec.graph.model.GraphModel
import org.neo4j.spec.graph.model.property.Property
import org.neo4j.spec.graph.model.type.Named
import org.neo4j.spec.graph.validate.Issue
import org.neo4j.spec.graph.validate.Validation
import org.neo4j.spec.graph.validate.jsonPointerOf
import org.neo4j.spec.graph.validate.tool.forEachTool

/**
 * Restricts the length of names and descriptions throughout the model.
 *
 * Lengths are counted in Unicode code points, so every library gives the same answer whatever its native string
 * representation (UTF-16 code units on the JVM and JS, UTF-8 bytes in Go and Rust).
 */
object StringLength : Validation {

    const val MAX_NAME_LENGTH = 256
    const val MAX_CONSTRAINT_INDEX_NAME_LENGTH = 800
    const val MAX_MODEL_DESCRIPTION_LENGTH = 64 * 1024
    const val MAX_DESCRIPTION_LENGTH = 8 * 1024
    internal const val LEGACY_DESCRIPTION_LENGTH = 1024

    override fun validate(model: GraphModel, issues: MutableList<Issue>) {
        check("name", model.name, MAX_NAME_LENGTH, issues, "name")
        check("description", model.description, MAX_MODEL_DESCRIPTION_LENGTH, issues, "description")

        forEachTool(model) { path, _, tool ->
            check("name", tool.name, MAX_NAME_LENGTH, issues, *path, "name")
            check("description", tool.description, MAX_DESCRIPTION_LENGTH, issues, *path, "description")
        }

        for ((nodeId, node) in model.nodes) {
            checkEntity(
                description = node.description,
                properties = node.properties,
                constraints = node.constraints,
                indexes = node.extensions.indexes,
                issues = issues,
                path = listOf("nodes", nodeId)
            )
        }

        for ((relationshipId, relationship) in model.relationships) {
            checkEntity(
                description = relationship.description,
                properties = relationship.properties,
                constraints = relationship.constraints,
                indexes = relationship.extensions.indexes,
                issues = issues,
                path = listOf("relationships", relationshipId)
            )
        }
    }

    private fun checkEntity(
        description: String,
        properties: Map<String, Property>,
        constraints: Map<String, Named>,
        indexes: Map<String, Named>,
        issues: MutableList<Issue>,
        path: List<Any>
    ) {
        check("description", description, MAX_DESCRIPTION_LENGTH, issues, *path.toTypedArray(), "description")
        for ((propertyId, property) in properties) {
            val propertyPath = (path + "properties" + propertyId).toTypedArray()
            check("name", propertyId, MAX_NAME_LENGTH, issues, *propertyPath)
            check("description", property.description, MAX_DESCRIPTION_LENGTH, issues, *propertyPath, "description")
        }
        for ((constraintId, constraint) in constraints) {
            val constraintPath = (path + "constraints" + constraintId).toTypedArray()
            check("name", constraint.name, MAX_CONSTRAINT_INDEX_NAME_LENGTH, issues, *constraintPath, "name")
        }
        for ((indexId, index) in indexes) {
            val indexPath = (path + "extensions" + "indexes" + indexId).toTypedArray()
            check("name", index.name, MAX_CONSTRAINT_INDEX_NAME_LENGTH, issues, *indexPath, "name")
        }
    }

    private fun check(field: String, value: String?, max: Int, issues: MutableList<Issue>, vararg path: Any) {
        if (value == null) return
        val length = codePointLength(value)
        if (length > max) {
            val pointer = jsonPointerOf(*path)
            issues.add(
                Issue(
                    code = "${field}_too_long",
                    message = "The $field at '$pointer' is $length characters long, the maximum is $max",
                    path = pointer,
                    details = mapOf("length" to length.toString(), "max" to max.toString())
                )
            )
        }
    }

    /** The number of Unicode code points in [value], counting each surrogate pair once. */
    internal fun codePointLength(value: String): Int {
        var count = 0
        var i = 0
        while (i < value.length) {
            if (value[i].isHighSurrogate() && i + 1 < value.length && value[i + 1].isLowSurrogate()) i++
            i++
            count++
        }
        return count
    }
}
