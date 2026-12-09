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
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.tool.Tool;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/** Tool ids must be 1 to 64 characters of letters, digits, underscores and hyphens. */
public final class ToolIds implements Validation {
    public static final ToolIds INSTANCE = new ToolIds();

    private static final int MAX_LENGTH = 64;

    private ToolIds() {}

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
        for (String id : tools.keySet()) {
            if (!valid(id)) {
                Map<String, String> details = new LinkedHashMap<>();
                details.put("value", id);
                String toolPath = path + Issue.jsonPointerOf(id);
                issues.add(new Issue(
                        "invalid_tool_id",
                        "The tool id '" + id + "' at '" + toolPath
                                + "' must be 1 to 64 letters, digits, underscores or hyphens",
                        toolPath,
                        details));
            }
        }
    }

    private static boolean valid(String id) {
        int length = id.codePointCount(0, id.length());
        if (length < 1 || length > MAX_LENGTH) {
            return false;
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok =
                    (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
