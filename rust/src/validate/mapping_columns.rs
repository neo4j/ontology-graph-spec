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

//! Columns a mapping identifies rows by are columns of the table they are read from: the
//! `identifying_columns` and the `relationship_column` of node identifiers are in the mapping's
//! table, and a `node_column` is in the table of each mapping of the end node in the same list.
//! Tables which aren't declared in `data_source_tables` are skipped.

use crate::model::mapping::{Mapping, RelationshipMapping};
use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

pub(crate) struct MappingColumns;

impl Validation for MappingColumns {
    fn name(&self) -> &'static str {
        "MappingColumns"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (list_id, mappings) in &model.extensions.data_source_mappings {
            for (index, mapping) in mappings.iter().enumerate() {
                let base = ptr!["extensions", "data_source_mappings", list_id, index];
                match mapping {
                    Mapping::Node(mapping) => identifying_columns(
                        model,
                        &mapping.table,
                        &mapping.identifying_columns,
                        &base,
                        issues,
                    ),
                    Mapping::Relationship(mapping) => {
                        validate_relationship(model, mappings, mapping, &base, issues);
                    }
                    Mapping::Query(_) => {}
                }
            }
        }
    }
}

fn identifying_columns(
    model: &GraphModel,
    table: &str,
    columns: &[String],
    base: &str,
    issues: &mut Vec<Issue>,
) {
    for (i, column) in columns.iter().enumerate() {
        check(
            model,
            table,
            column,
            &format!("{base}/identifying_columns/{i}"),
            issues,
        );
    }
}

fn validate_relationship(
    model: &GraphModel,
    mappings: &[Mapping],
    mapping: &RelationshipMapping,
    base: &str,
    issues: &mut Vec<Issue>,
) {
    identifying_columns(
        model,
        &mapping.table,
        &mapping.identifying_columns,
        base,
        issues,
    );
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
        let mut node_tables: Vec<&str> = Vec::new();
        for other in mappings {
            if let Mapping::Node(node_mapping) = other {
                if Some(node_mapping.node.as_str()) == node_id
                    && !node_tables.contains(&node_mapping.table.as_str())
                {
                    node_tables.push(&node_mapping.table);
                }
            }
        }
        for (i, identifier) in identifiers.iter().enumerate() {
            let path = format!("{base}/{field}/{i}");
            check(
                model,
                &mapping.table,
                &identifier.relationship_column,
                &format!("{path}/relationship_column"),
                issues,
            );
            let Some(node_column) = &identifier.node_column else {
                continue;
            };
            for table in &node_tables {
                check(
                    model,
                    table,
                    node_column,
                    &format!("{path}/node_column"),
                    issues,
                );
            }
        }
    }
}

fn check(model: &GraphModel, table_id: &str, column: &str, path: &str, issues: &mut Vec<Issue>) {
    let Some(table) = model.extensions.data_source_tables.get(table_id) else {
        return;
    };
    if table.columns.iter().any(|c| c.name == column) {
        return;
    }
    issues.push(Issue::with_details(
        "unknown_mapping_column",
        format!("Column '{column}' is not a column of table '{table_id}'"),
        path,
        [("table", table_id), ("column", column)],
    ));
}
