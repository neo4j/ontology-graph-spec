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

//! The validators that walk the relationship mappings of a model's data sources.

use crate::model::mapping::{IdentifierMapping, Mapping};
use crate::model::property::Neo4jType;
use crate::model::relationship::Relationship;
use crate::model::source::Table;
use crate::model::GraphModel;

use super::duplicate::duplicate_entry_issues;
use super::node_mapping::find_node_mappings;
use super::relationship::{relationship_walk, RelationshipValidation};
use super::{ptr, Issue, Validation};

/// A relationship mapping and where it lives in the model's mappings.
pub(crate) struct LocatedRelationshipMapping<'a> {
    pub list_id: &'a str,
    pub index: usize,
    pub mapping: &'a crate::model::mapping::RelationshipMapping,
}

/// Finds every mapping of `relationship_id` along with where each lives in the model's mappings.
pub(crate) fn find_relationship_mappings<'a>(
    model: &'a GraphModel,
    relationship_id: &str,
) -> Vec<LocatedRelationshipMapping<'a>> {
    let mut found = Vec::new();
    for (list_id, mappings) in &model.extensions.data_source_mappings {
        for (index, mapping) in mappings.iter().enumerate() {
            if let Mapping::Relationship(mapping) = mapping {
                if mapping.relationship == relationship_id {
                    found.push(LocatedRelationshipMapping {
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

pub(crate) struct RelationshipMappingKey;

impl RelationshipValidation for RelationshipMappingKey {
    fn validate_relationship(
        &self,
        model: &GraphModel,
        relationship_id: &str,
        relationship: &Relationship,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_relationship_mappings(model, relationship_id) {
            for (key_index, property_id) in
                located.mapping.identifying_properties.iter().enumerate()
            {
                if relationship.properties.contains_key(property_id) {
                    continue;
                }
                issues.push(Issue::with_details(
                    "invalid_relationship_mapping_key",
                    format!(
                        "Mapping key '{property_id}' is not a property of relationship \
                         '{relationship_id}'"
                    ),
                    ptr![
                        "extensions",
                        "data_source_mappings",
                        located.list_id,
                        located.index,
                        "identifying_properties",
                        key_index
                    ],
                    [
                        ("relationship", relationship_id.to_owned()),
                        ("property", property_id.clone()),
                    ],
                ));
            }
        }
    }
}

relationship_walk!(RelationshipMappingKey);

pub(crate) struct RelationshipMappingKeyDuplicate;

impl RelationshipValidation for RelationshipMappingKeyDuplicate {
    fn validate_relationship(
        &self,
        model: &GraphModel,
        relationship_id: &str,
        _relationship: &Relationship,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_relationship_mappings(model, relationship_id) {
            for (field, values) in [
                (
                    "identifying_properties",
                    &located.mapping.identifying_properties,
                ),
                ("identifying_columns", &located.mapping.identifying_columns),
            ] {
                issues.extend(duplicate_entry_issues(
                    "duplicate_relationship_mapping_key",
                    "mapping key",
                    &format!("relationship '{relationship_id}'"),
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

relationship_walk!(RelationshipMappingKeyDuplicate);

/// Whether the model's data source is structured, so mappings are expected: it has node or
/// relationship mappings or, without any mappings, data source tables, but not only query
/// mappings.
fn has_structured_data_source(model: &GraphModel) -> bool {
    let mut has_query = false;
    for mapping in model.extensions.data_source_mappings.values().flatten() {
        match mapping {
            Mapping::Node(_) | Mapping::Relationship(_) => return true,
            Mapping::Query(_) => has_query = true,
        }
    }
    !has_query && !model.extensions.data_source_tables.is_empty()
}

/// Both ends of a relationship mapping say how to find their node, covering a key of that node.
pub(crate) struct RelationshipEndpointMapping;

impl RelationshipValidation for RelationshipEndpointMapping {
    fn validate_relationship(
        &self,
        model: &GraphModel,
        relationship_id: &str,
        relationship: &Relationship,
        issues: &mut Vec<Issue>,
    ) {
        if !has_structured_data_source(model) {
            return;
        }
        let mappings = find_relationship_mappings(model, relationship_id);
        if mappings.is_empty() {
            for end in ["source", "target"] {
                issues.push(missing_endpoint(
                    relationship_id,
                    end,
                    ptr!["relationships", relationship_id],
                ));
            }
            return;
        }
        for located in mappings {
            let base = ptr![
                "extensions",
                "data_source_mappings",
                located.list_id,
                located.index
            ];
            validate_endpoint(
                model,
                relationship_id,
                &relationship.from.node,
                "source",
                &located.mapping.from_node_identifier,
                format!("{base}/from_node_identifier"),
                issues,
            );
            validate_endpoint(
                model,
                relationship_id,
                &relationship.to.node,
                "target",
                &located.mapping.to_node_identifier,
                format!("{base}/to_node_identifier"),
                issues,
            );
        }
    }
}

relationship_walk!(RelationshipEndpointMapping);

fn missing_endpoint(relationship_id: &str, end: &str, path: String) -> Issue {
    Issue::new(
        &format!("missing_relationship_{end}_mapping"),
        format!("Relationship '{relationship_id}' mapping has no {end} node mapping"),
        path,
    )
}

fn validate_endpoint(
    model: &GraphModel,
    relationship_id: &str,
    node_id: &str,
    end: &str,
    identifiers: &[IdentifierMapping],
    path: String,
    issues: &mut Vec<Issue>,
) {
    if identifiers.is_empty() {
        issues.push(missing_endpoint(relationship_id, end, path));
        return;
    }
    let properties: Vec<&str> = identifiers
        .iter()
        .filter_map(|it| it.node_property.as_deref())
        .collect();
    let columns: Vec<&str> = identifiers
        .iter()
        .filter_map(|it| it.node_column.as_deref())
        .collect();
    let mut identifying = false;
    let mut covered = false;
    for located in find_node_mappings(model, node_id) {
        for (key, available) in [
            (&located.mapping.identifying_properties, &properties),
            (&located.mapping.identifying_columns, &columns),
        ] {
            if key.is_empty() {
                continue;
            }
            identifying = true;
            if key.iter().all(|it| available.contains(&it.as_str())) {
                covered = true;
            }
        }
    }
    if identifying && !covered {
        issues.push(Issue::new(
            &format!("missing_relationship_{end}_mapping"),
            format!(
                "Relationship '{relationship_id}' {end} mapping does not cover a key of node \
                 '{node_id}'"
            ),
            path,
        ));
    }
}

/// The relationship column of a node identifier holds values the node's property can be set to.
pub(crate) struct RelationshipEndpointColumnType;

impl RelationshipValidation for RelationshipEndpointColumnType {
    fn validate_relationship(
        &self,
        model: &GraphModel,
        relationship_id: &str,
        relationship: &Relationship,
        issues: &mut Vec<Issue>,
    ) {
        for located in find_relationship_mappings(model, relationship_id) {
            let Some(table) = model
                .extensions
                .data_source_tables
                .get(&located.mapping.table)
            else {
                continue;
            };
            let base = ptr![
                "extensions",
                "data_source_mappings",
                located.list_id,
                located.index
            ];
            for (node_id, field, identifiers) in [
                (
                    &relationship.from.node,
                    "from_node_identifier",
                    &located.mapping.from_node_identifier,
                ),
                (
                    &relationship.to.node,
                    "to_node_identifier",
                    &located.mapping.to_node_identifier,
                ),
            ] {
                validate_endpoint_column_types(
                    model,
                    node_id,
                    &located.mapping.table,
                    table,
                    identifiers,
                    &format!("{base}/{field}"),
                    issues,
                );
            }
        }
    }
}

relationship_walk!(RelationshipEndpointColumnType);

fn validate_endpoint_column_types(
    model: &GraphModel,
    node_id: &str,
    table_id: &str,
    table: &Table,
    identifiers: &[IdentifierMapping],
    end_path: &str,
    issues: &mut Vec<Issue>,
) {
    let Some(node) = model.nodes.get(node_id) else {
        return;
    };
    for (identifier_index, identifier) in identifiers.iter().enumerate() {
        let Some(property_id) = &identifier.node_property else {
            continue;
        };
        let Some(property) = node.properties.get(property_id) else {
            continue;
        };
        if property.r#type == Neo4jType::Any {
            continue;
        }
        let Some(column) = table
            .columns
            .iter()
            .find(|it| it.name == identifier.relationship_column)
        else {
            continue;
        };
        if column.supported.is_empty() {
            continue;
        }
        let cloud_sourced = find_node_mappings(model, node_id)
            .iter()
            .any(|node_mapping| {
                node_mapping.mapping.properties.contains_key(property_id)
                    && model
                        .extensions
                        .data_source_tables
                        .get(&node_mapping.mapping.table)
                        .and_then(|node_table| {
                            let column = &node_mapping.mapping.properties[property_id].column;
                            node_table.columns.iter().find(|it| &it.name == column)
                        })
                        .is_some_and(|it| !it.supported.is_empty())
            });
        if !cloud_sourced || column.supported.contains(&property.r#type) {
            continue;
        }
        issues.push(Issue::new(
            "incompatible_relationship_endpoint_column_type",
            format!(
                "The field '{}' (raw type: {}, supported Neo4j type(s): {}) of table '{table_id}' \
                 cannot be converted to the '{property_id}' ({}) property on the '{}' node.",
                column.name,
                column.r#type,
                column
                    .supported
                    .iter()
                    .map(Neo4jType::as_str)
                    .collect::<Vec<_>>()
                    .join(", "),
                property.r#type.as_str(),
                node.labels.identifier.as_deref().unwrap_or_default(),
            ),
            format!("{end_path}/{identifier_index}/relationship_column"),
        ));
    }
}

pub(crate) struct RelationshipMappingReferences;

impl Validation for RelationshipMappingReferences {
    fn name(&self) -> &'static str {
        "RelationshipMappingReferences"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let Mapping::Relationship(mapping) = mapping else {
                    continue;
                };
                match model.relationships.get(&mapping.relationship) {
                    None => issues.push(Issue::new(
                        "missing_relationship_mapping_relationship",
                        format!(
                            "Missing relationship with id '{}' for relationship mapping",
                            mapping.relationship
                        ),
                        ptr![
                            "extensions",
                            "data_source_mappings",
                            list_id,
                            index,
                            "relationship"
                        ],
                    )),
                    Some(relationship) => {
                        for property_id in mapping.properties.keys() {
                            if !relationship.properties.contains_key(property_id) {
                                issues.push(Issue::with_details(
                                    "invalid_relationship_mapping_property",
                                    format!(
                                        "Mapping property '{property_id}' is not a property of \
                                         relationship '{}'",
                                        mapping.relationship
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
                                        ("relationship", mapping.relationship.clone()),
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
                        "missing_relationship_mapping_table",
                        format!(
                            "Missing table with id '{}' for relationship mapping",
                            mapping.table
                        ),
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
