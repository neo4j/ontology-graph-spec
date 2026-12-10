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
package org.neo4j.spec.graph.model.tool;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.neo4j.spec.graph.model.type.ToolType;

/** A query that can be offered as a tool. Descriptive only, nothing executes it. */
public final class Tool {
    private final ToolType type;

    private final String name;

    private final String description;

    private final String query;

    private final Map<String, ToolParameter> parameters;

    private Tool(Builder builder) {
        this.type = builder.type;
        this.name = builder.name;
        this.description = builder.description;
        this.query = builder.query;
        this.parameters = builder.parameters;
    }

    public static Builder builder(ToolType type, String name, String description, String query) {
        return new Builder(type, name, description, query);
    }

    /** What the tool does with its query. */
    public ToolType getType() {
        return this.type;
    }

    /** Name of the tool. */
    public String getName() {
        return this.name;
    }

    /** Description of the tool. */
    public String getDescription() {
        return this.description;
    }

    /** The query of the tool. */
    public String getQuery() {
        return this.query;
    }

    /** Parameters of the query keyed by parameter name. */
    public Map<String, ToolParameter> getParameters() {
        return this.parameters;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Tool)) return false;
        Tool that = (Tool) other;
        return Objects.equals(type, that.type)
                && Objects.equals(name, that.name)
                && Objects.equals(description, that.description)
                && Objects.equals(query, that.query)
                && Objects.equals(parameters, that.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, name, description, query, parameters);
    }

    @Override
    public String toString() {
        return "Tool(type=" + type + ", name=" + name + ", description=" + description + ", query=" + query
                + ", parameters=" + parameters + ")";
    }

    public static final class Builder {
        private ToolType type;
        private String name;
        private String description;
        private String query;
        private Map<String, ToolParameter> parameters = new LinkedHashMap<>();

        private Builder(ToolType type, String name, String description, String query) {
            this.type = type;
            this.name = name;
            this.description = description;
            this.query = query;
        }

        public Builder type(ToolType type) {
            this.type = type;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder query(String query) {
            this.query = query;
            return this;
        }

        public Builder parameters(Map<String, ToolParameter> parameters) {
            this.parameters = parameters;
            return this;
        }

        public Tool build() {
            Objects.requireNonNull(type, "Field 'type' is required");
            Objects.requireNonNull(name, "Field 'name' is required");
            Objects.requireNonNull(description, "Field 'description' is required");
            Objects.requireNonNull(query, "Field 'query' is required");
            return new Tool(this);
        }
    }
}
