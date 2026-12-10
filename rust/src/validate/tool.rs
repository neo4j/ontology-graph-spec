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

//! The validators that walk tools: their ids.

use indexmap::IndexMap;

use crate::model::tool::Tool;
use crate::model::GraphModel;

use super::{Issue, Validation};

/// Every tool of the model with the JSON pointer of its owner's `tools` map (without the tool id).
pub(crate) fn tool_maps(model: &GraphModel) -> Vec<(Vec<String>, &IndexMap<String, Tool>)> {
    let mut maps = vec![(
        vec!["extensions".to_owned(), "tools".to_owned()],
        &model.extensions.tools,
    )];
    for (id, node) in &model.nodes {
        maps.push((
            ["nodes", id, "extensions", "tools"]
                .map(str::to_owned)
                .into(),
            &node.extensions.tools,
        ));
    }
    for (id, relationship) in &model.relationships {
        maps.push((
            ["relationships", id, "extensions", "tools"]
                .map(str::to_owned)
                .into(),
            &relationship.extensions.tools,
        ));
    }
    maps
}

/// The pointer of a tool, or of a field below it.
pub(crate) fn tool_path(map: &[String], tool_id: &str, rest: &[&str]) -> String {
    let mut segments: Vec<&str> = map.iter().map(String::as_str).collect();
    segments.push(tool_id);
    segments.extend_from_slice(rest);
    let segments: Vec<super::Seg<'_>> = segments.into_iter().map(super::Seg::Key).collect();
    super::json_pointer(&segments)
}

const MAX_TOOL_ID_LENGTH: usize = 64;

/// Tool ids are 1 to 64 letters, digits, underscores or hyphens.
pub(crate) struct ToolId;

impl Validation for ToolId {
    fn name(&self) -> &'static str {
        "ToolId"
    }

    fn validate(&self, model: &GraphModel, issues: &mut Vec<Issue>) {
        for (map, tools) in tool_maps(model) {
            for tool_id in tools.keys() {
                let length = tool_id.chars().count();
                let valid = (1..=MAX_TOOL_ID_LENGTH).contains(&length)
                    && tool_id
                        .chars()
                        .all(|c| c.is_ascii_alphanumeric() || c == '_' || c == '-');
                if !valid {
                    issues.push(Issue::with_details(
                        "invalid_tool_id",
                        format!(
                            "Tool id '{tool_id}' must be 1 to {MAX_TOOL_ID_LENGTH} letters, digits, underscores or hyphens"
                        ),
                        tool_path(&map, tool_id, &[]),
                        [("value", tool_id.as_str())],
                    ));
                }
            }
        }
    }
}
