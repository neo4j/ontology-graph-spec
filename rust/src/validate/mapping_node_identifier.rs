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

//! Each identifier matching the end node of a relationship mapping sets exactly one of
//! `node_property` and `node_column`, and a `node_property` is a property of that end node.

use crate::model::mapping::{IdentifierMapping, Mapping};
use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

pub(crate) struct MappingNodeIdentifier;

impl Validation for MappingNodeIdentifier {
    fn name(&self) -> &'static str {
        "MappingNodeIdentifier"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let Mapping::Relationship(mapping) = mapping else {
                    continue;
                };
                let relationship = model.relationships.get(&mapping.relationship);
                let ends = [
                    (
                        "from_node_identifier",
                        &mapping.from_node_identifier,
                        relationship.map(|r| r.from.node.as_str()),
                    ),
                    (
                        "to_node_identifier",
                        &mapping.to_node_identifier,
                        relationship.map(|r| r.to.node.as_str()),
                    ),
                ];
                for (field, identifiers, node_id) in ends {
                    for (i, identifier) in identifiers.iter().enumerate() {
                        let path = ptr![
                            "extensions",
                            "data_source_mappings",
                            list_id,
                            index,
                            field,
                            i
                        ];
                        validate_identifier(
                            model,
                            &mapping.relationship,
                            node_id,
                            identifier,
                            &path,
                            issues,
                        );
                    }
                }
            }
        }
    }
}

fn validate_identifier(
    model: &GraphModel,
    relationship_id: &str,
    node_id: Option<&str>,
    identifier: &IdentifierMapping,
    path: &str,
    issues: &mut Vec<Issue>,
) {
    if identifier.node_property.is_none() == identifier.node_column.is_none() {
        issues.push(Issue::with_details(
            "invalid_mapping_node_identifier",
            format!(
                "A node identifier of a '{relationship_id}' mapping must set exactly one of                  node_property and node_column"
            ),
            path,
            [("relationship", relationship_id)],
        ));
        return;
    }
    let Some(property_id) = &identifier.node_property else {
        return;
    };
    let Some(node_id) = node_id else {
        return;
    };
    let Some(node) = model.nodes.get(node_id) else {
        return;
    };
    if !node.properties.contains_key(property_id) {
        issues.push(Issue::with_details(
            "unknown_mapping_node_identifier_property",
            format!(
                "Node identifier property '{property_id}' is not a property of node '{node_id}'"
            ),
            format!("{path}/node_property"),
            [("node", node_id), ("property", property_id.as_str())],
        ));
    }
}
