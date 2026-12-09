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

//! The mappings of a model identify nodes and relationships either by properties or by columns,
//! never both. The first identifying field, in mapping set then list order, fixes the style, and
//! every field of the other style is reported.

use crate::model::mapping::Mapping;
use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

const PROPERTIES: &str = "properties";
const COLUMNS: &str = "columns";

pub(crate) struct MappingIdentification;

impl Validation for MappingIdentification {
    fn name(&self) -> &'static str {
        "MappingIdentification"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        let mut style: Option<&'static str> = None;
        for (field_style, path) in fields(model) {
            match style {
                None => style = Some(field_style),
                Some(style) if style != field_style => issues.push(Issue::with_details(
                    "mixed_mapping_identification",
                    format!(
                        "Mappings are identified by {style}, so this one can't be identified by {field_style}"
                    ),
                    path,
                    [("style", style)],
                )),
                Some(_) => {}
            }
        }
    }
}

fn fields(model: &GraphModel) -> Vec<(&'static str, String)> {
    let mut fields = Vec::new();
    for (list_id, mappings) in &model.extensions.data_source_mappings {
        for (index, mapping) in mappings.iter().enumerate() {
            let base = ptr!["extensions", "data_source_mappings", list_id, index];
            let (properties, columns) = match mapping {
                Mapping::Node(m) => (&m.identifying_properties, &m.identifying_columns),
                Mapping::Relationship(m) => (&m.identifying_properties, &m.identifying_columns),
                Mapping::Query(_) => continue,
            };
            if !properties.is_empty() {
                fields.push((PROPERTIES, format!("{base}/identifying_properties")));
            }
            if !columns.is_empty() {
                fields.push((COLUMNS, format!("{base}/identifying_columns")));
            }
            let Mapping::Relationship(mapping) = mapping else {
                continue;
            };
            for (field, identifiers) in [
                ("from_node_identifier", &mapping.from_node_identifier),
                ("to_node_identifier", &mapping.to_node_identifier),
            ] {
                for (i, identifier) in identifiers.iter().enumerate() {
                    if identifier.node_property.is_some() {
                        fields.push((PROPERTIES, format!("{base}/{field}/{i}/node_property")));
                    }
                    if identifier.node_column.is_some() {
                        fields.push((COLUMNS, format!("{base}/{field}/{i}/node_column")));
                    }
                }
            }
        }
    }
    fields
}
