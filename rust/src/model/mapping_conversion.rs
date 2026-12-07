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

//! Converting the mappings of a model between identifying by properties and by columns.

use std::error::Error;
use std::fmt;

use indexmap::IndexMap;

use super::mapping::{IdentifierMapping, Mapping, PropertyMapping};
use super::GraphModel;

/// How the mappings of a model identify rows.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub enum MappingIdentification {
    /// By ids of the properties the columns are mapped to.
    Properties,
    /// By names of the columns.
    Columns,
}

/// A model's mappings can't be converted: a property or column has no counterpart, or an end node
/// doesn't have exactly one node mapping in the set.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct MappingConversionError {
    message: String,
}

impl MappingConversionError {
    fn new(message: String) -> Self {
        Self { message }
    }
}

impl fmt::Display for MappingConversionError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(&self.message)
    }
}

impl Error for MappingConversionError {}

type Properties = IndexMap<String, PropertyMapping>;

pub(crate) fn convert(
    model: &GraphModel,
    target: MappingIdentification,
) -> Result<GraphModel, MappingConversionError> {
    let mut copy = model.clone();
    let relationships = &copy.relationships;
    for (set_id, mappings) in &mut copy.extensions.data_source_mappings {
        let nodes: Vec<(String, Properties)> = mappings
            .iter()
            .filter_map(|mapping| match mapping {
                Mapping::Node(node) => Some((node.node.clone(), node.properties.clone())),
                _ => None,
            })
            .collect();
        for (index, mapping) in mappings.iter_mut().enumerate() {
            let at = format!("mapping {index} of '{set_id}'");
            match mapping {
                Mapping::Node(node) => convert_identifying(
                    &node.properties,
                    &mut node.identifying_properties,
                    &mut node.identifying_columns,
                    target,
                    &at,
                )?,
                Mapping::Relationship(relationship) => {
                    convert_identifying(
                        &relationship.properties,
                        &mut relationship.identifying_properties,
                        &mut relationship.identifying_columns,
                        target,
                        &at,
                    )?;
                    let definition = relationships.get(&relationship.relationship);
                    convert_identifiers(
                        &mut relationship.from_node_identifier,
                        definition.map(|r| r.from.node.as_str()),
                        &nodes,
                        target,
                        &at,
                    )?;
                    convert_identifiers(
                        &mut relationship.to_node_identifier,
                        definition.map(|r| r.to.node.as_str()),
                        &nodes,
                        target,
                        &at,
                    )?;
                }
                _ => {}
            }
        }
    }
    Ok(copy)
}

fn convert_identifying(
    properties: &Properties,
    identifying_properties: &mut Vec<String>,
    identifying_columns: &mut Vec<String>,
    target: MappingIdentification,
    at: &str,
) -> Result<(), MappingConversionError> {
    let (from, to) = match target {
        MappingIdentification::Columns => (identifying_properties, identifying_columns),
        MappingIdentification::Properties => (identifying_columns, identifying_properties),
    };
    let converted = from
        .iter()
        .map(|id| match target {
            MappingIdentification::Columns => column(properties, id, at),
            MappingIdentification::Properties => property(properties, id, at),
        })
        .collect::<Result<Vec<_>, _>>()?;
    from.clear();
    for value in converted {
        if !to.contains(&value) {
            to.push(value);
        }
    }
    Ok(())
}

fn convert_identifiers(
    identifiers: &mut [IdentifierMapping],
    node_id: Option<&str>,
    nodes: &[(String, Properties)],
    target: MappingIdentification,
    at: &str,
) -> Result<(), MappingConversionError> {
    let pending = |identifier: &IdentifierMapping| match target {
        MappingIdentification::Columns => identifier.node_property.is_some(),
        MappingIdentification::Properties => identifier.node_column.is_some(),
    };
    if !identifiers.iter().any(pending) {
        return Ok(());
    }
    let candidates: Vec<&Properties> = nodes
        .iter()
        .filter(|(id, _)| Some(id.as_str()) == node_id)
        .map(|(_, properties)| properties)
        .collect();
    let [properties] = candidates.as_slice() else {
        return Err(MappingConversionError::new(format!(
            "The end node '{}' of {at} has {} node mappings in the same set, expected exactly one",
            node_id.unwrap_or("null"),
            candidates.len()
        )));
    };
    let context = format!("node '{}' in {at}", node_id.unwrap_or("null"));
    for identifier in identifiers.iter_mut().filter(|i| pending(i)) {
        match target {
            MappingIdentification::Columns => {
                let id = identifier.node_property.take().unwrap_or_default();
                identifier.node_column = Some(column(properties, &id, &context)?);
            }
            MappingIdentification::Properties => {
                let name = identifier.node_column.take().unwrap_or_default();
                identifier.node_property = Some(property(properties, &name, &context)?);
            }
        }
    }
    Ok(())
}

fn column(
    properties: &Properties,
    property: &str,
    at: &str,
) -> Result<String, MappingConversionError> {
    properties
        .get(property)
        .map(|mapping| mapping.column.clone())
        .ok_or_else(|| {
            MappingConversionError::new(format!(
                "Property '{property}' of {at} isn't mapped to a column"
            ))
        })
}

fn property(
    properties: &Properties,
    column: &str,
    at: &str,
) -> Result<String, MappingConversionError> {
    properties
        .iter()
        .find(|(_, mapping)| mapping.column == column)
        .map(|(id, _)| id.clone())
        .ok_or_else(|| {
            MappingConversionError::new(format!(
                "Column '{column}' of {at} isn't mapped to a property"
            ))
        })
}
