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
package org.neo4j.spec.graph.model.extension.mapping;

import java.util.Objects;

/**
 * Matches a node at one end of a mapped relationship, by one of its identifying properties or columns, to a column of
 * the relationship's table. Exactly one of node_property and node_column is set.
 */
public final class IdentifierMapping {
    private String nodeProperty;

    private String nodeColumn;

    private String relationshipColumn;

    private IdentifierMapping(Builder builder) {
        this.nodeProperty = builder.nodeProperty;
        this.nodeColumn = builder.nodeColumn;
        this.relationshipColumn = builder.relationshipColumn;
    }

    public static Builder builder(String relationshipColumn) {
        return new Builder(relationshipColumn);
    }

    /** Id of an identifying property of the node. */
    public String getNodeProperty() {
        return this.nodeProperty;
    }

    public void setNodeProperty(String value) {
        this.nodeProperty = value;
    }

    /** Name of an identifying column of the node's table. */
    public String getNodeColumn() {
        return this.nodeColumn;
    }

    public void setNodeColumn(String value) {
        this.nodeColumn = value;
    }

    /** Name of the column of the relationship's table holding the node's value. */
    public String getRelationshipColumn() {
        return this.relationshipColumn;
    }

    public void setRelationshipColumn(String value) {
        this.relationshipColumn = value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof IdentifierMapping)) return false;
        IdentifierMapping that = (IdentifierMapping) other;
        return Objects.equals(nodeProperty, that.nodeProperty)
                && Objects.equals(nodeColumn, that.nodeColumn)
                && Objects.equals(relationshipColumn, that.relationshipColumn);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nodeProperty, nodeColumn, relationshipColumn);
    }

    @Override
    public String toString() {
        return "IdentifierMapping(nodeProperty=" + nodeProperty + ", nodeColumn=" + nodeColumn + ", relationshipColumn="
                + relationshipColumn + ")";
    }

    public static final class Builder {
        private String nodeProperty = null;
        private String nodeColumn = null;
        private String relationshipColumn;

        private Builder(String relationshipColumn) {
            this.relationshipColumn = relationshipColumn;
        }

        public Builder nodeProperty(String nodeProperty) {
            this.nodeProperty = nodeProperty;
            return this;
        }

        public Builder nodeColumn(String nodeColumn) {
            this.nodeColumn = nodeColumn;
            return this;
        }

        public Builder relationshipColumn(String relationshipColumn) {
            this.relationshipColumn = relationshipColumn;
            return this;
        }

        public IdentifierMapping build() {
            Objects.requireNonNull(relationshipColumn, "Field 'relationship_column' is required");
            return new IdentifierMapping(this);
        }
    }
}
