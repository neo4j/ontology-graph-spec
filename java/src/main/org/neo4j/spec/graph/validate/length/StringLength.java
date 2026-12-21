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
package org.neo4j.spec.graph.validate.length;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.property.Property;
import org.neo4j.spec.graph.model.tool.Tool;
import org.neo4j.spec.graph.model.type.Named;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/**
 * Restricts the length of names and descriptions throughout the model.
 */
public final class StringLength implements Validation {
    public static final StringLength INSTANCE = new StringLength();

    public final int MAX_NAME_LENGTH;

    public final int MAX_CONSTRAINT_INDEX_NAME_LENGTH;

    public final int MAX_MODEL_DESCRIPTION_LENGTH;

    public final int MAX_DESCRIPTION_LENGTH;

    public final int LEGACY_DESCRIPTION_LENGTH;

    private StringLength() {
        this.MAX_NAME_LENGTH = 256;
        this.MAX_CONSTRAINT_INDEX_NAME_LENGTH = 800;
        this.MAX_MODEL_DESCRIPTION_LENGTH = 64 * 1024;
        this.MAX_DESCRIPTION_LENGTH = 8 * 1024;
        this.LEGACY_DESCRIPTION_LENGTH = 1024;
    }

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        check("name", model.getName(), this.MAX_NAME_LENGTH, Issue.jsonPointerOf("name"), issues);
        check(
                "description",
                model.getDescription(),
                this.MAX_MODEL_DESCRIPTION_LENGTH,
                Issue.jsonPointerOf("description"),
                issues);
        checkTools(
                Issue.jsonPointerOf("extensions", "tools"),
                model.getExtensions().getTools(),
                issues);
        for (var entry : model.getNodes().entrySet()) {
            var nodeId = entry.getKey();
            var node = entry.getValue();
            checkEntity(
                    Issue.jsonPointerOf("nodes", nodeId),
                    node.getDescription(),
                    node.getProperties(),
                    node.getConstraints(),
                    node.getExtensions().getIndexes(),
                    issues);
            checkTools(
                    Issue.jsonPointerOf("nodes", nodeId, "extensions", "tools"),
                    node.getExtensions().getTools(),
                    issues);
        }
        for (var entry : model.getRelationships().entrySet()) {
            var relationshipId = entry.getKey();
            var relationship = entry.getValue();
            checkEntity(
                    Issue.jsonPointerOf("relationships", relationshipId),
                    relationship.getDescription(),
                    relationship.getProperties(),
                    relationship.getConstraints(),
                    relationship.getExtensions().getIndexes(),
                    issues);
            checkTools(
                    Issue.jsonPointerOf("relationships", relationshipId, "extensions", "tools"),
                    relationship.getExtensions().getTools(),
                    issues);
        }
    }

    private void checkTools(String path, Map<String, Tool> tools, List<Issue> issues) {
        for (var entry : tools.entrySet()) {
            String toolPath = path + Issue.jsonPointerOf(entry.getKey());
            Tool tool = entry.getValue();
            check("name", tool.getName(), this.MAX_NAME_LENGTH, toolPath + Issue.jsonPointerOf("name"), issues);
            check(
                    "description",
                    tool.getDescription(),
                    this.MAX_DESCRIPTION_LENGTH,
                    toolPath + Issue.jsonPointerOf("description"),
                    issues);
        }
    }

    private void checkEntity(
            String path,
            String description,
            Map<String, Property> properties,
            Map<String, ? extends Named> constraints,
            Map<String, ? extends Named> indexes,
            List<Issue> issues) {
        check(
                "description",
                description,
                this.MAX_DESCRIPTION_LENGTH,
                path + Issue.jsonPointerOf("description"),
                issues);
        for (var entry : properties.entrySet()) {
            var propertyId = entry.getKey();
            var property = entry.getValue();
            String propertyPath = path + Issue.jsonPointerOf("properties", propertyId);
            check("name", propertyId, this.MAX_NAME_LENGTH, propertyPath, issues);
            check(
                    "description",
                    property.getDescription(),
                    this.MAX_DESCRIPTION_LENGTH,
                    propertyPath + Issue.jsonPointerOf("description"),
                    issues);
        }
        for (var entry : constraints.entrySet()) {
            var constraintId = entry.getKey();
            var constraint = entry.getValue();
            String constraintPath = path + Issue.jsonPointerOf("constraints", constraintId, "name");
            check("name", constraint.getName(), this.MAX_CONSTRAINT_INDEX_NAME_LENGTH, constraintPath, issues);
        }
        for (var entry : indexes.entrySet()) {
            var indexId = entry.getKey();
            var index = entry.getValue();
            String indexPath = path + Issue.jsonPointerOf("extensions", "indexes", indexId, "name");
            check("name", index.getName(), this.MAX_CONSTRAINT_INDEX_NAME_LENGTH, indexPath, issues);
        }
    }

    private void check(String field, String value, int max, String path, List<Issue> issues) {
        if (value == null) {
            return;
        }
        // Count Unicode code points rather than UTF-16 code units so every library agrees
        int length = value.codePointCount(0, value.length());
        if (length > max) {
            Map<String, String> details = new LinkedHashMap<>();
            details.put("length", String.valueOf(length));
            details.put("max", String.valueOf(max));
            issues.add(new Issue(
                    field + "_too_long",
                    "The " + field + " at '" + path + "' is " + length + " characters long, the maximum is " + max,
                    path,
                    details));
        }
    }
}
