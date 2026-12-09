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

import org.neo4j.spec.graph.model.extension.GraphModelExtensions
import org.neo4j.spec.graph.model.extension.GraphModelExtensionsJs
import org.neo4j.spec.graph.model.extension.mapping.JsMappingTest
import org.neo4j.spec.graph.model.extension.toClass
import org.neo4j.spec.graph.model.extension.toJs
import js.objects.toRecord
import org.neo4j.spec.graph.model.property.Neo4jType

class GraphModelExtensionsToolsJsTest : JsMappingTest<GraphModelExtensions, GraphModelExtensionsJs>() {

    override fun createClass() = GraphModelExtensions(
        tools = mutableMapOf(
            "find_person" to Tool(
                type = ToolType.CANONICAL_READ_QUERY,
                name = "Find person",
                description = "Finds a person by name",
                query = "MATCH (p:Person {name: \$name}) RETURN p",
                parameters = mutableMapOf("name" to ToolParameter(Neo4jType.STRING, "The name"))
            )
        )
    )

    override fun toJs(k: GraphModelExtensions): GraphModelExtensionsJs = k.toJs()

    override fun toClass(js: GraphModelExtensionsJs): GraphModelExtensions = js.toClass()

    override fun verifyJsObject(jsObject: GraphModelExtensionsJs) {
        assertJsEquals(
            toolJs(
                type = "CANONICAL_READ_QUERY",
                name = "Find person",
                description = "Finds a person by name",
                query = "MATCH (p:Person {name: \$name}) RETURN p",
                parameters = mapOf("name" to toolParameterJs("STRING", "The name")).toRecord()
            ),
            jsObject.tools["find_person"]
        )
    }
}
