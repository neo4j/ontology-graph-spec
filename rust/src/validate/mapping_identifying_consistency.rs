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

//! Relationship mappings match nodes by the identifying properties or columns of the node, so every
//! mapping of a node must use the same ones, whichever table backs it. Likewise every mapping of a
//! relationship. The first mapping, in mapping set then list order, fixes them and each later
//! mapping with different `identifying_properties` or `identifying_columns` is reported, ignoring
//! order. Node mappings without any are skipped, they are reported by `missing_node_mapping_key`.

use std::collections::BTreeSet;

use indexmap::IndexMap;

use crate::model::mapping::Mapping;
use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

pub(crate) struct MappingIdentifyingConsistency;

struct Identifying<'a> {
    properties: BTreeSet<&'a str>,
    columns: BTreeSet<&'a str>,
    base: String,
}

impl<'a> Identifying<'a> {
    fn new(properties: &'a [String], columns: &'a [String], base: String) -> Self {
        Identifying {
            properties: properties.iter().map(String::as_str).collect(),
            columns: columns.iter().map(String::as_str).collect(),
            base,
        }
    }
}

impl Validation for MappingIdentifyingConsistency {
    fn name(&self) -> &'static str {
        "MappingIdentifyingConsistency"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        let mut nodes: IndexMap<&str, Vec<Identifying>> = IndexMap::new();
        let mut relationships: IndexMap<&str, Vec<Identifying>> = IndexMap::new();
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let base = ptr!["extensions", "data_source_mappings", list_id, index];
                match mapping {
                    Mapping::Node(m) => {
                        let identifying = Identifying::new(
                            &m.identifying_properties,
                            &m.identifying_columns,
                            base,
                        );
                        if !identifying.properties.is_empty() || !identifying.columns.is_empty() {
                            nodes.entry(&m.node).or_default().push(identifying);
                        }
                    }
                    Mapping::Relationship(m) => relationships
                        .entry(&m.relationship)
                        .or_default()
                        .push(Identifying::new(
                            &m.identifying_properties,
                            &m.identifying_columns,
                            base,
                        )),
                    Mapping::Query(_) => {}
                }
            }
        }
        for (id, found) in &nodes {
            report("inconsistent_node_mapping_key", "node", id, found, issues);
        }
        for (id, found) in &relationships {
            report(
                "inconsistent_relationship_mapping_key",
                "relationship",
                id,
                found,
                issues,
            );
        }
    }
}

fn report(code: &str, kind: &str, id: &str, found: &[Identifying], issues: &mut Vec<Issue>) {
    let Some((first, rest)) = found.split_first() else {
        return;
    };
    for other in rest {
        for (field, same) in [
            (
                "identifying_properties",
                other.properties == first.properties,
            ),
            ("identifying_columns", other.columns == first.columns),
        ] {
            if same {
                continue;
            }
            issues.push(Issue::with_details(
                code,
                format!(
                    "Every mapping of {kind} '{id}' must have the same {field} as its first mapping"
                ),
                format!("{}/{field}", other.base),
                [(kind, id)],
            ));
        }
    }
}
