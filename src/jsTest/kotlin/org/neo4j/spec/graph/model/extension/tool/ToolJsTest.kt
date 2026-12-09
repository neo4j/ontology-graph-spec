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

import org.neo4j.spec.graph.model.extension.mapping.JsMappingTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith

class ToolJsTest : JsMappingTest<Tool, ToolJs>() {

    override fun createClass() = Tool(
        type = ToolType.CANONICAL_WRITE_QUERY,
        name = "Create movie",
        description = "Creates a movie",
        query = "CREATE (:Movie {title: \$title})",
        parameters = mutableMapOf(
            "title" to ToolParameter(ToolParameterType.STRING, "The title"),
            "released" to ToolParameter(ToolParameterType.INTEGER),
            "rating" to ToolParameter(ToolParameterType.FLOAT),
            "featured" to ToolParameter(ToolParameterType.BOOLEAN),
            "tags" to ToolParameter(ToolParameterType.LIST_STRING),
            "years" to ToolParameter(ToolParameterType.LIST_INTEGER),
            "scores" to ToolParameter(ToolParameterType.LIST_FLOAT),
            "flags" to ToolParameter(ToolParameterType.LIST_BOOLEAN)
        )
    )

    override fun toJs(k: Tool): ToolJs = k.toJs()

    override fun toClass(js: ToolJs): Tool = js.toClass()

    override fun verifyJsObject(jsObject: ToolJs) {
        assertEquals("CANONICAL_WRITE_QUERY", jsObject.type)
        assertEquals("Create movie", jsObject.name)
        assertEquals("Creates a movie", jsObject.description)
        assertEquals("CREATE (:Movie {title: \$title})", jsObject.query)
        assertJsEquals(toolParameterJs("STRING", "The title"), jsObject.parameters["title"])
        assertJsEquals(toolParameterJs("INTEGER"), jsObject.parameters["released"])
        assertJsEquals(toolParameterJs("LIST<STRING>"), jsObject.parameters["tags"])
        assertJsEquals(toolParameterJs("LIST<BOOLEAN>"), jsObject.parameters["flags"])
    }

    @Test
    fun rejectsUnknownToolType() {
        val js = toolJs("CANONICAL_QUERY", "name", "description", "RETURN 1")
        assertFails { js.toClass() }
    }

    @Test
    fun rejectsUnknownParameterType() {
        val js = toolParameterJs("LIST STRING")
        val error = assertFailsWith<IllegalStateException> { js.toClass("tags") }
        assertEquals("Invalid tool parameter type 'LIST STRING' for tool parameter 'tags'", error.message)
    }
}
