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

import java.util.Objects;
import org.neo4j.spec.graph.model.type.ToolParameterType;

/** A parameter of a tool's query. */
public final class ToolParameter {
    private final ToolParameterType type;

    private final String description;

    private ToolParameter(Builder builder) {
        this.type = builder.type;
        this.description = builder.description;
    }

    public static Builder builder(ToolParameterType type) {
        return new Builder(type);
    }

    /** Type of the parameter. */
    public ToolParameterType getType() {
        return this.type;
    }

    /** Description of the parameter. */
    public String getDescription() {
        return this.description;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ToolParameter)) return false;
        ToolParameter that = (ToolParameter) other;
        return Objects.equals(type, that.type) && Objects.equals(description, that.description);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, description);
    }

    @Override
    public String toString() {
        return "ToolParameter(type=" + type + ", description=" + description + ")";
    }

    public static final class Builder {
        private ToolParameterType type;
        private String description = "";

        private Builder(ToolParameterType type) {
            this.type = type;
        }

        public Builder type(ToolParameterType type) {
            this.type = type;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public ToolParameter build() {
            Objects.requireNonNull(type, "Field 'type' is required");
            return new ToolParameter(this);
        }
    }
}
