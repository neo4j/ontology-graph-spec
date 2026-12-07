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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.neo4j.spec.graph.model.extension.CustomExtensions;

/** Maps rows of a table to relationships. */
public final class RelationshipMapping implements Mapping, CustomExtensions {
    private String relationship;

    private String table;

    private final TargetMapping fromNode;

    private final TargetMapping toNode;

    private String matchLabel;

    private final Map<String, PropertyMapping> properties;

    private MappingMode mode;

    private final List<String> identifyingProperties;

    private final List<String> identifyingColumns;

    private final List<String> key;

    private String dependsOn;

    private String id;

    private final Map<String, Object> custom;

    private RelationshipMapping(Builder builder) {
        this.relationship = builder.relationship;
        this.table = builder.table;
        this.fromNode = builder.fromNode;
        this.toNode = builder.toNode;
        this.matchLabel = builder.matchLabel;
        this.properties = builder.properties;
        this.mode = builder.mode;
        this.identifyingProperties = builder.identifyingProperties;
        this.identifyingColumns = builder.identifyingColumns;
        this.key = builder.key;
        this.dependsOn = builder.dependsOn;
        this.id = builder.id;
        this.custom = builder.custom;
    }

    public static Builder builder(String relationship, String table, TargetMapping fromNode, TargetMapping toNode) {
        return new Builder(relationship, table, fromNode, toNode);
    }

    /** Id of the relationship being mapped. */
    public String getRelationship() {
        return this.relationship;
    }

    public void setRelationship(String value) {
        this.relationship = value;
    }

    /** Id of the source table. */
    public String getTable() {
        return this.table;
    }

    public void setTable(String value) {
        this.table = value;
    }

    /** How the start node of the relationship is matched. */
    public TargetMapping getFromNode() {
        return this.fromNode;
    }

    /** How the end node of the relationship is matched. */
    public TargetMapping getToNode() {
        return this.toNode;
    }

    /** Label used to match existing relationships. */
    public String getMatchLabel() {
        return this.matchLabel;
    }

    public void setMatchLabel(String value) {
        this.matchLabel = value;
    }

    /** Mappings from property ids to source columns. */
    public Map<String, PropertyMapping> getProperties() {
        return this.properties;
    }

    /** Whether relationships are merged with existing relationships or always created. */
    public MappingMode getMode() {
        return this.mode;
    }

    public void setMode(MappingMode value) {
        this.mode = value;
    }

    /**
     * Ids of the properties which identify a relationship. Only one of identifying_properties and identifying_columns is used
     * across the mappings of a model.
     */
    public List<String> getIdentifyingProperties() {
        return this.identifyingProperties;
    }

    /**
     * Names of the source columns which identify a relationship, which don't need to be mapped to a property. Only one of
     * identifying_properties and identifying_columns is used across the mappings of a model.
     */
    public List<String> getIdentifyingColumns() {
        return this.identifyingColumns;
    }

    /**
     * Ids of the properties which identify a relationship.
     *
     * @deprecated use {@link #getIdentifyingProperties()}, 1.2.0 documents are migrated to it.
     */
    @Deprecated
    public List<String> getKey() {
        return this.key;
    }

    /** Id of another mapping in the same list which must be imported before this one. Empty when there is no dependency. */
    public String getDependsOn() {
        return this.dependsOn;
    }

    public void setDependsOn(String value) {
        this.dependsOn = value;
    }

    /** Optional id of this mapping, so other mappings in the same list can reference it in depends_on. */
    public String getId() {
        return this.id;
    }

    public void setId(String value) {
        this.id = value;
    }

    /** User-defined arbitrary data. */
    @Override
    public Map<String, Object> getCustom() {
        return this.custom;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof RelationshipMapping)) return false;
        RelationshipMapping that = (RelationshipMapping) other;
        return Objects.equals(relationship, that.relationship)
                && Objects.equals(table, that.table)
                && Objects.equals(fromNode, that.fromNode)
                && Objects.equals(toNode, that.toNode)
                && Objects.equals(matchLabel, that.matchLabel)
                && Objects.equals(properties, that.properties)
                && Objects.equals(mode, that.mode)
                && Objects.equals(identifyingProperties, that.identifyingProperties)
                && Objects.equals(identifyingColumns, that.identifyingColumns)
                && Objects.equals(key, that.key)
                && Objects.equals(dependsOn, that.dependsOn)
                && Objects.equals(id, that.id)
                && Objects.equals(custom, that.custom);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                relationship,
                table,
                fromNode,
                toNode,
                matchLabel,
                properties,
                mode,
                identifyingProperties,
                identifyingColumns,
                key,
                dependsOn,
                id,
                custom);
    }

    @Override
    public String toString() {
        return "RelationshipMapping(relationship=" + relationship + ", table=" + table + ", fromNode=" + fromNode
                + ", toNode=" + toNode + ", matchLabel=" + matchLabel + ", properties=" + properties + ", mode=" + mode
                + ", identifyingProperties=" + identifyingProperties + ", identifyingColumns="
                + identifyingColumns + ", key=" + key + ", dependsOn=" + dependsOn + ", id=" + id + ", custom=" + custom
                + ")";
    }

    public static final class Builder {
        private String relationship;
        private String table;
        private TargetMapping fromNode;
        private TargetMapping toNode;
        private String matchLabel = null;
        private Map<String, PropertyMapping> properties = new LinkedHashMap<>();
        private MappingMode mode = MappingMode.MERGE;
        private List<String> identifyingProperties = new ArrayList<>();
        private List<String> identifyingColumns = new ArrayList<>();
        private List<String> key = new ArrayList<>();
        private String dependsOn = "";
        private String id = "";
        private Map<String, Object> custom = new LinkedHashMap<>();

        private Builder(String relationship, String table, TargetMapping fromNode, TargetMapping toNode) {
            this.relationship = relationship;
            this.table = table;
            this.fromNode = fromNode;
            this.toNode = toNode;
        }

        public Builder relationship(String relationship) {
            this.relationship = relationship;
            return this;
        }

        public Builder table(String table) {
            this.table = table;
            return this;
        }

        public Builder fromNode(TargetMapping fromNode) {
            this.fromNode = fromNode;
            return this;
        }

        public Builder toNode(TargetMapping toNode) {
            this.toNode = toNode;
            return this;
        }

        public Builder matchLabel(String matchLabel) {
            this.matchLabel = matchLabel;
            return this;
        }

        public Builder properties(Map<String, PropertyMapping> properties) {
            this.properties = properties;
            return this;
        }

        public Builder mode(MappingMode mode) {
            this.mode = mode;
            return this;
        }

        public Builder identifyingProperties(List<String> identifyingProperties) {
            this.identifyingProperties = identifyingProperties;
            return this;
        }

        public Builder identifyingColumns(List<String> identifyingColumns) {
            this.identifyingColumns = identifyingColumns;
            return this;
        }

        /**
         * @deprecated use {@link #identifyingProperties(List)}
         */
        @Deprecated
        public Builder key(List<String> key) {
            this.key = key;
            return this;
        }

        public Builder dependsOn(String dependsOn) {
            this.dependsOn = dependsOn;
            return this;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder custom(Map<String, Object> custom) {
            this.custom = custom;
            return this;
        }

        public RelationshipMapping build() {
            Objects.requireNonNull(relationship, "Field 'relationship' is required");
            Objects.requireNonNull(table, "Field 'table' is required");
            Objects.requireNonNull(fromNode, "Field 'from_node' is required");
            Objects.requireNonNull(toNode, "Field 'to_node' is required");
            return new RelationshipMapping(this);
        }
    }
}
