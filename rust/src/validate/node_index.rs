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

//! The validators that walk the indexes of nodes.

use crate::model::node::{Node, NodeIndex};
use crate::model::GraphModel;

use super::constraint::missing_property_issues;
use super::node::{node_walk, NodeValidation};
use super::{ptr, Issue, Validation};

pub(crate) struct NodeIndexesExists;

impl NodeValidation for NodeIndexesExists {
    fn validate_index(
        &self,
        _model: &GraphModel,
        node_id: &str,
        node: &Node,
        index_id: &str,
        index: &NodeIndex,
        issues: &mut Vec<Issue>,
    ) {
        issues.extend(missing_property_issues(
            &node.properties,
            &index.properties,
            "missing_node_index_property",
            |property| format!("Missing property with id '{property}' for node index '{index_id}'"),
            &ptr![
                "nodes",
                node_id,
                "extensions",
                "indexes",
                index_id,
                "properties"
            ],
        ));
    }
}

node_walk!(NodeIndexesExists);

pub(crate) struct NodeIndexOptions;

impl NodeValidation for NodeIndexOptions {
    fn validate_index(
        &self,
        _model: &GraphModel,
        node_id: &str,
        _node: &Node,
        index_id: &str,
        index: &NodeIndex,
        issues: &mut Vec<Issue>,
    ) {
        if let Some(options) = &index.options {
            if options.index_type() != index.r#type {
                issues.push(Issue::new(
                    "node_index_type_options_mismatch",
                    format!(
                        "Cannot use options type '{}' with node index '{index_id}' type '{}'",
                        options.index_type(),
                        index.r#type
                    ),
                    ptr![
                        "nodes",
                        node_id,
                        "extensions",
                        "indexes",
                        index_id,
                        "options"
                    ],
                ));
            }
        }
    }
}

node_walk!(NodeIndexOptions);

pub(crate) struct NodeIndexProperties;

impl NodeValidation for NodeIndexProperties {
    fn validate_index(
        &self,
        _model: &GraphModel,
        node_id: &str,
        _node: &Node,
        index_id: &str,
        index: &NodeIndex,
        issues: &mut Vec<Issue>,
    ) {
        if index.properties.is_empty() {
            issues.push(Issue::new(
                "missing_node_index_properties",
                format!("Index '{index_id}' on node '{node_id}' must have at least one property"),
                ptr![
                    "nodes",
                    node_id,
                    "extensions",
                    "indexes",
                    index_id,
                    "properties"
                ],
            ));
        }
    }
}

node_walk!(NodeIndexProperties);

pub(crate) struct NodeIndexPropertyDuplicate;

impl NodeValidation for NodeIndexPropertyDuplicate {
    fn validate_index(
        &self,
        _model: &GraphModel,
        node_id: &str,
        _node: &Node,
        index_id: &str,
        index: &NodeIndex,
        issues: &mut Vec<Issue>,
    ) {
        issues.extend(super::duplicate::duplicate_entry_issues(
            "duplicate_node_index_property",
            "property",
            &format!("index '{index_id}' on node '{node_id}'"),
            &index.properties,
            &ptr![
                "nodes",
                node_id,
                "extensions",
                "indexes",
                index_id,
                "properties"
            ],
        ));
    }
}

node_walk!(NodeIndexPropertyDuplicate);

pub(crate) struct NodeIndexLabelDuplicate;

impl NodeValidation for NodeIndexLabelDuplicate {
    fn validate_index(
        &self,
        _model: &GraphModel,
        node_id: &str,
        _node: &Node,
        index_id: &str,
        index: &NodeIndex,
        issues: &mut Vec<Issue>,
    ) {
        issues.extend(super::duplicate::duplicate_entry_issues(
            "duplicate_node_index_label",
            "label",
            &format!("index '{index_id}' on node '{node_id}'"),
            &index.labels,
            &ptr![
                "nodes",
                node_id,
                "extensions",
                "indexes",
                index_id,
                "labels"
            ],
        ));
    }
}

node_walk!(NodeIndexLabelDuplicate);
