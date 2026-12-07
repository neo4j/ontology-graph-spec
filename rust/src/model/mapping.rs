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

//! Mappings from data source tables to the graph, used for importing.

use super::custom::CustomValue;
use super::de::string_lenient;
use indexmap::IndexMap;
use serde::{Deserialize, Serialize};

use crate::model::is_default;

/// A mapping from a data source table to the graph. Either a node, relationship or query mapping.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "UPPERCASE")]
#[non_exhaustive]
pub enum Mapping {
    #[serde(rename = "NODE")]
    Node(NodeMapping),
    #[serde(rename = "RELATIONSHIP")]
    Relationship(RelationshipMapping),
    #[serde(rename = "QUERY")]
    Query(QueryMapping),
}

impl Mapping {
    /// Optional id of this mapping, so other mappings in the same list can reference it in
    /// `depends_on`.
    #[must_use]
    pub fn id(&self) -> &str {
        match self {
            Mapping::Node(mapping) => &mapping.id,
            Mapping::Relationship(mapping) => &mapping.id,
            Mapping::Query(mapping) => &mapping.id,
        }
    }

    /// Id of another mapping in the same list which must be imported before this one, or empty
    /// when there is no dependency.
    #[must_use]
    pub fn depends_on(&self) -> &str {
        match self {
            Mapping::Node(mapping) => &mapping.depends_on,
            Mapping::Relationship(mapping) => &mapping.depends_on,
            Mapping::Query(mapping) => &mapping.depends_on,
        }
    }
}

use super::types::string_enum;

string_enum! {
    /// Write approach used when importing data (merged into existing data or always created).
    pub enum MappingMode {
        /// Merge with existing data.
        #[default]
        Merge => "MERGE",
        /// Always create new data.
        Create => "CREATE",
    }
}

/// Maps rows of a table to nodes.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct NodeMapping {
    /// Id of the node being mapped.
    #[serde(deserialize_with = "string_lenient")]
    pub node: String,
    /// Id of the source table.
    #[serde(deserialize_with = "string_lenient")]
    pub table: String,
    /// Mappings from property ids to source columns.
    pub properties: IndexMap<String, PropertyMapping>,
    /// Whether nodes are merged with existing nodes or always created.
    #[serde(default, skip_serializing_if = "is_default")]
    pub mode: MappingMode,
    /// Label used to match existing nodes.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub match_label: Option<String>,
    /// Ids of the properties which identify a node. Only one of `identifying_properties` and
    /// `identifying_columns` is used across the mappings of a model.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub identifying_properties: Vec<String>,
    /// Names of the source columns which identify a node, which don't need to be mapped to a
    /// property. Only one of `identifying_properties` and `identifying_columns` is used across
    /// the mappings of a model.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub identifying_columns: Vec<String>,
    /// Deprecated: use `identifying_properties` instead. Ids of the properties which identify a
    /// node. Documents of released versions before 1.2.0 are migrated to `identifying_properties`
    /// when decoded.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub key: Vec<String>,
    /// Id of another mapping in the same list which must be imported before this one. Empty when
    /// there is no dependency.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub depends_on: String,
    /// Optional id of this mapping, so other mappings in the same list can reference it in
    /// `depends_on`.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub id: String,
    /// User-defined arbitrary data.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub custom: IndexMap<String, CustomValue>,
}

/// Maps rows of a table to relationships.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct RelationshipMapping {
    /// Id of the relationship being mapped.
    #[serde(deserialize_with = "string_lenient")]
    pub relationship: String,
    /// Id of the source table.
    #[serde(deserialize_with = "string_lenient")]
    pub table: String,
    /// How the start node of the relationship is matched, one entry per identifying property or
    /// column.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub from_node_identifier: Vec<IdentifierMapping>,
    /// How the end node of the relationship is matched, one entry per identifying property or
    /// column.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub to_node_identifier: Vec<IdentifierMapping>,
    /// Label used to match existing relationships.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub match_label: Option<String>,
    /// Mappings from property ids to source columns.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub properties: IndexMap<String, PropertyMapping>,
    /// Whether relationships are merged with existing relationships or always created.
    #[serde(default, skip_serializing_if = "is_default")]
    pub mode: MappingMode,
    /// Ids of the properties which identify a relationship.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub identifying_properties: Vec<String>,
    /// Names of the source columns which identify a relationship, which don't need to be mapped
    /// to a property.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub identifying_columns: Vec<String>,
    /// Deprecated: use `from_node_identifier` instead. How the start node of the relationship is
    /// matched. Documents of released versions before 1.3.0 are migrated to
    /// `from_node_identifier` when decoded.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub from_node: Option<Box<TargetMapping>>,
    /// Deprecated: use `to_node_identifier` instead. How the end node of the relationship is
    /// matched. Documents of released versions before 1.3.0 are migrated to
    /// `to_node_identifier` when decoded.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub to_node: Option<Box<TargetMapping>>,
    /// Deprecated: use `identifying_properties` instead. Ids of the properties which identify a
    /// relationship. Documents of released versions before 1.2.0 are migrated to
    /// `identifying_properties` when decoded.
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub key: Vec<String>,
    /// Id of another mapping in the same list which must be imported before this one. Empty when
    /// there is no dependency.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub depends_on: String,
    /// Optional id of this mapping, so other mappings in the same list can reference it in
    /// `depends_on`.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub id: String,
    /// User-defined arbitrary data.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub custom: IndexMap<String, CustomValue>,
}

/// Maps the results of a query run against a table.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct QueryMapping {
    /// Id of the source table.
    #[serde(deserialize_with = "string_lenient")]
    pub table: String,
    /// The query to run.
    #[serde(deserialize_with = "string_lenient")]
    pub query: String,
    /// Id of another mapping in the same list which must be imported before this one. Empty when
    /// there is no dependency.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub depends_on: String,
    /// Optional id of this mapping, so other mappings in the same list can reference it in
    /// `depends_on`.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub id: String,
    /// User-defined arbitrary data.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub custom: IndexMap<String, CustomValue>,
}

/// Maps a property to a source column.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct PropertyMapping {
    /// Name of the source column.
    #[serde(deserialize_with = "string_lenient")]
    pub column: String,
}

/// Identifies a node at one end of a mapped relationship.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct TargetMapping {
    /// Label of the node.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub label: String,
    /// Mappings from property ids to source columns used to match the node.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub properties: IndexMap<String, PropertyMapping>,
}

/// Matches a node at one end of a mapped relationship, by one of its identifying properties or
/// columns, to a column of the relationship's table. Exactly one of `node_property` and
/// `node_column` is set.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct IdentifierMapping {
    /// Id of an identifying property of the node.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub node_property: Option<String>,
    /// Name of an identifying column of the node's table.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub node_column: Option<String>,
    /// Name of the column of the relationship's table holding the node's value.
    #[serde(deserialize_with = "string_lenient")]
    pub relationship_column: String,
}
