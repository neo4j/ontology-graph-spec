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

//! The validators that walk the node mappings of a model's data sources.

use crate::model::mapping::Mapping;
use crate::model::node::Node;
use crate::model::property::Neo4jType;
use crate::model::GraphModel;

use super::duplicate::duplicate_entry_issues;
use super::node::{node_walk, NodeValidation};
use super::{ptr, Issue, Validation};

/// A node mapping and where it lives in the model's mappings.
pub(crate) struct LocatedNodeMapping<'a> {
    pub list_id: &'a str,
    pub index: usize,
    pub mapping: &'a crate::model::mapping::NodeMapping,
}

/// Finds every mapping of `node_id` along with where each lives in the model's mappings.
pub(crate) fn find_node_mappings<'a>(
    model: &'a GraphModel,
    node_id: &str,
) -> Vec<LocatedNodeMapping<'a>> {
    let mut found = Vec::new();
    for (list_id, mappings) in &model.extensions.data_source_mappings {
        for (index, mapping) in mappings.iter().enumerate() {
            if let Mapping::Node(mapping) = mapping {
                if mapping.node == node_id {
                    found.push(LocatedNodeMapping {
                        list_id,
                        index,
                        mapping,
                    });
                }
            }
        }
    }
    found
}

pub(crate) struct NodeMappingKey;

impl NodeValidation for NodeMappingKey {
    fn validate_node(
        &self,
        model: &GraphModel,
        node_id: &str,
        node: &Node,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_node_mappings(model, node_id) {
            if located.mapping.identifying_properties.is_empty()
                && located.mapping.identifying_columns.is_empty()
            {
                issues.push(Issue::new(
                    "missing_node_mapping_key",
                    format!("Node '{node_id}' has no mapping key defined"),
                    ptr![
                        "extensions",
                        "data_source_mappings",
                        located.list_id,
                        located.index,
                        "identifying_properties"
                    ],
                ));
            }
            for (key_index, property_id) in
                located.mapping.identifying_properties.iter().enumerate()
            {
                if node.properties.contains_key(property_id) {
                    continue;
                }
                issues.push(Issue::with_details(
                    "invalid_node_mapping_key",
                    format!("Mapping key '{property_id}' is not a property of node '{node_id}'"),
                    ptr![
                        "extensions",
                        "data_source_mappings",
                        located.list_id,
                        located.index,
                        "identifying_properties",
                        key_index
                    ],
                    [
                        ("node", node_id.to_owned()),
                        ("property", property_id.clone()),
                    ],
                ));
            }
        }
    }
}

node_walk!(NodeMappingKey);

pub(crate) struct NodeMappingKeyDuplicate;

impl NodeValidation for NodeMappingKeyDuplicate {
    fn validate_node(
        &self,
        model: &GraphModel,
        node_id: &str,
        _node: &Node,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_node_mappings(model, node_id) {
            for (field, values) in [
                (
                    "identifying_properties",
                    &located.mapping.identifying_properties,
                ),
                ("identifying_columns", &located.mapping.identifying_columns),
            ] {
                issues.extend(duplicate_entry_issues(
                    "duplicate_node_mapping_key",
                    "mapping key",
                    &format!("node '{node_id}'"),
                    values,
                    &ptr![
                        "extensions",
                        "data_source_mappings",
                        located.list_id,
                        located.index,
                        field
                    ],
                ));
            }
        }
    }
}

node_walk!(NodeMappingKeyDuplicate);

pub(crate) struct NodeMappingKeyType;

impl NodeValidation for NodeMappingKeyType {
    fn validate_node(
        &self,
        model: &GraphModel,
        node_id: &str,
        node: &Node,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_node_mappings(model, node_id) {
            for (key_index, property_id) in
                located.mapping.identifying_properties.iter().enumerate()
            {
                let Some(property) = node.properties.get(property_id) else {
                    continue;
                };
                if !property.r#type.is_bulk_importable_key_type() {
                    issues.push(Issue::new(
                        "invalid_node_mapping_key_type",
                        format!("Mapping key '{property_id}' on node '{node_id}' must be STRING or INTEGER"),
                        ptr![
                            "extensions",
                            "data_source_mappings",
                            located.list_id,
                            located.index,
                            "identifying_properties",
                            key_index
                        ],
                    ));
                }
            }
            let Some(table) = model
                .extensions
                .data_source_tables
                .get(&located.mapping.table)
            else {
                continue;
            };
            for (key_index, column_name) in located.mapping.identifying_columns.iter().enumerate() {
                let Some(column) = table.columns.iter().find(|c| &c.name == column_name) else {
                    continue;
                };
                let supported = &column.supported;
                if supported.is_empty()
                    || supported.iter().any(Neo4jType::is_bulk_importable_key_type)
                {
                    continue;
                }
                issues.push(Issue::new(
                    "invalid_node_mapping_key_type",
                    format!(
                        "Mapping key column '{column_name}' on node '{node_id}' must support STRING or INTEGER"
                    ),
                    ptr![
                        "extensions",
                        "data_source_mappings",
                        located.list_id,
                        located.index,
                        "identifying_columns",
                        key_index
                    ],
                ));
            }
        }
    }
}

node_walk!(NodeMappingKeyType);

pub(crate) struct NodeMappingReferences;

impl Validation for NodeMappingReferences {
    fn name(&self) -> &'static str {
        "NodeMappingReferences"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let Mapping::Node(mapping) = mapping else {
                    continue;
                };
                match model.nodes.get(&mapping.node) {
                    None => issues.push(Issue::new(
                        "missing_node_mapping_node",
                        format!("Missing node with id '{}' for node mapping", mapping.node),
                        ptr!["extensions", "data_source_mappings", list_id, index, "node"],
                    )),
                    Some(node) => {
                        for property_id in mapping.properties.keys() {
                            if !node.properties.contains_key(property_id) {
                                issues.push(Issue::with_details(
                                    "invalid_node_mapping_property",
                                    format!(
                                        "Mapping property '{property_id}' is not a property of node \
                                         '{}'",
                                        mapping.node
                                    ),
                                    ptr![
                                        "extensions",
                                        "data_source_mappings",
                                        list_id,
                                        index,
                                        "properties",
                                        property_id
                                    ],
                                    [
                                        ("node", mapping.node.clone()),
                                        ("property", property_id.clone()),
                                    ],
                                ));
                            }
                        }
                    }
                }
                if !model
                    .extensions
                    .data_source_tables
                    .contains_key(&mapping.table)
                {
                    issues.push(Issue::new(
                        "missing_node_mapping_table",
                        format!("Missing table with id '{}' for node mapping", mapping.table),
                        ptr![
                            "extensions",
                            "data_source_mappings",
                            list_id,
                            index,
                            "table"
                        ],
                    ));
                }
            }
        }
    }
}
