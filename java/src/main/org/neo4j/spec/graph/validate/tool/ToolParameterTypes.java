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
package org.neo4j.spec.graph.validate.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.property.Neo4jType;
import org.neo4j.spec.graph.model.tool.Tool;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/** Tool parameters only support a few simple types. */
public final class ToolParameterTypes implements Validation {
    public static final ToolParameterTypes INSTANCE = new ToolParameterTypes();

    private static final Set<Neo4jType> SUPPORTED = Set.of(
            Neo4jType.STRING,
            Neo4jType.INTEGER,
            Neo4jType.FLOAT,
            Neo4jType.BOOLEAN,
            Neo4jType.LIST_STRING,
            Neo4jType.LIST_INTEGER,
            Neo4jType.LIST_FLOAT,
            Neo4jType.LIST_BOOLEAN);

    private ToolParameterTypes() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        check(Issue.jsonPointerOf("extensions", "tools"), model.getExtensions().getTools(), issues);
        for (var entry : model.getNodes().entrySet()) {
            check(
                    Issue.jsonPointerOf("nodes", entry.getKey(), "extensions", "tools"),
                    entry.getValue().getExtensions().getTools(),
                    issues);
        }
        for (var entry : model.getRelationships().entrySet()) {
            check(
                    Issue.jsonPointerOf("relationships", entry.getKey(), "extensions", "tools"),
                    entry.getValue().getExtensions().getTools(),
                    issues);
        }
    }

    private static void check(String path, Map<String, Tool> tools, List<Issue> issues) {
        for (var tool : tools.entrySet()) {
            for (var parameter : tool.getValue().getParameters().entrySet()) {
                Neo4jType type = parameter.getValue().getType();
                if (!SUPPORTED.contains(type)) {
                    String parameterPath =
                            path + Issue.jsonPointerOf(tool.getKey(), "parameters", parameter.getKey(), "type");
                    Map<String, String> details = new LinkedHashMap<>();
                    details.put("value", type.value());
                    issues.add(new Issue(
                            "invalid_tool_parameter_type",
                            "The tool parameter type '" + type.value() + "' at '" + parameterPath
                                    + "' isn't supported, use STRING, INTEGER, FLOAT, BOOLEAN or a list of those",
                            parameterPath,
                            details));
                }
            }
        }
    }
}
