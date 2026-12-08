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

//! The `key` of node and relationship mappings and the `from_node` and `to_node` of relationship
//! mappings are deprecated and only read from documents of older versions, which are migrated to
//! `identifying_properties`, `from_node_identifier` and `to_node_identifier`. A field still set
//! after migration is ignored by every other check, so it is reported with the field which
//! replaces it.

use crate::model::mapping::Mapping;
use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

pub(crate) struct MappingDeprecatedFields;

impl Validation for MappingDeprecatedFields {
    fn name(&self) -> &'static str {
        "MappingDeprecatedFields"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let base = ptr!["extensions", "data_source_mappings", list_id, index];
                match mapping {
                    Mapping::Node(m) => {
                        report(
                            !m.key.is_empty(),
                            "key",
                            "identifying_properties",
                            &base,
                            issues,
                        );
                    }
                    Mapping::Relationship(m) => {
                        report(
                            !m.key.is_empty(),
                            "key",
                            "identifying_properties",
                            &base,
                            issues,
                        );
                        report(
                            m.from_node.is_some(),
                            "from_node",
                            "from_node_identifier",
                            &base,
                            issues,
                        );
                        report(
                            m.to_node.is_some(),
                            "to_node",
                            "to_node_identifier",
                            &base,
                            issues,
                        );
                    }
                    Mapping::Query(_) => {}
                }
            }
        }
    }
}

fn report(set: bool, field: &str, replacement: &str, base: &str, issues: &mut Vec<Issue>) {
    if !set {
        return;
    }
    issues.push(Issue::with_details(
        "deprecated_mapping_field",
        format!(
            "The mapping field '{field}' is deprecated and ignored, use '{replacement}' instead"
        ),
        format!("{base}/{field}"),
        [("field", field), ("replacement", replacement)],
    ));
}
