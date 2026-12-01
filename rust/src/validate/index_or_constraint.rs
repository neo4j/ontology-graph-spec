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

//! Index and constraint names must be unique across the whole model, as Neo4j keeps a single
//! namespace for every index and constraint in a database, on nodes and relationships alike.

use crate::model::GraphModel;

use super::{ptr, Issue, Validation};

/// Any name used by more than one index or constraint is a
/// `duplicate_index_or_constraint_name`, attached to every index and constraint carrying that
/// name. Names are compared exactly, and blank and missing names are skipped.
pub(crate) struct IndexOrConstraintNameConflict;

/// A named index or constraint: its name, how an issue describes it and where its name lives.
struct Named {
    name: String,
    description: String,
    path: String,
}

impl Validation for IndexOrConstraintNameConflict {
    fn name(&self) -> &'static str {
        stringify!(IndexOrConstraintNameConflict)
    }

    // A model-wide analysis, so it drives itself instead of riding a per-entity walk: the
    // duplicate-name set is computed once, not once per node or relationship.
    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        let mut named = Vec::new();
        let mut add = |name: Option<&String>, description: String, path: String| {
            if let Some(name) = name.filter(|name| !name.trim().is_empty()) {
                named.push(Named {
                    name: name.clone(),
                    description,
                    path,
                });
            }
        };

        for (node_id, node) in &model.nodes {
            for (index_id, index) in &node.extensions.indexes {
                add(
                    index.name.as_ref(),
                    format!("Index '{index_id}' on node '{node_id}'"),
                    ptr!["nodes", node_id, "extensions", "indexes", index_id, "name"],
                );
            }
            for (constraint_id, constraint) in &node.constraints {
                add(
                    constraint.name.as_ref(),
                    format!("Constraint '{constraint_id}' on node '{node_id}'"),
                    ptr!["nodes", node_id, "constraints", constraint_id, "name"],
                );
            }
        }
        for (relationship_id, relationship) in &model.relationships {
            for (index_id, index) in &relationship.extensions.indexes {
                add(
                    index.name.as_ref(),
                    format!("Index '{index_id}' on relationship '{relationship_id}'"),
                    ptr![
                        "relationships",
                        relationship_id,
                        "extensions",
                        "indexes",
                        index_id,
                        "name"
                    ],
                );
            }
            for (constraint_id, constraint) in &relationship.constraints {
                add(
                    constraint.name.as_ref(),
                    format!("Constraint '{constraint_id}' on relationship '{relationship_id}'"),
                    ptr![
                        "relationships",
                        relationship_id,
                        "constraints",
                        constraint_id,
                        "name"
                    ],
                );
            }
        }

        let mut counts: std::collections::HashMap<&str, usize> = std::collections::HashMap::new();
        for entry in &named {
            *counts.entry(entry.name.as_str()).or_default() += 1;
        }
        for entry in &named {
            if counts[entry.name.as_str()] > 1 {
                issues.push(Issue::new(
                    "duplicate_index_or_constraint_name",
                    format!(
                        "{} reuses name '{}' already used by another index or constraint",
                        entry.description, entry.name
                    ),
                    entry.path.clone(),
                ));
            }
        }
    }
}
