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

//! A tool: a named, described query a consumer such as an agent can run against the graph.
//!
//! Tools are descriptive only: nothing in the library executes one.

use super::de::string_lenient;
use indexmap::IndexMap;
use serde::{Deserialize, Serialize};

use super::property::Neo4jType;
use super::types::ToolType;

/// A tool attached to the model, a node or a relationship.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct Tool {
    /// What the tool's query does.
    pub r#type: ToolType,
    /// Human readable name of the tool.
    #[serde(deserialize_with = "string_lenient")]
    pub name: String,
    /// What the tool is for.
    #[serde(deserialize_with = "string_lenient")]
    pub description: String,
    /// The query the tool runs.
    #[serde(deserialize_with = "string_lenient")]
    pub query: String,
    /// Parameters of the query keyed by name.
    #[serde(default, skip_serializing_if = "IndexMap::is_empty")]
    pub parameters: IndexMap<String, ToolParameter>,
}

/// A parameter of a [`Tool`]'s query.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub struct ToolParameter {
    /// Type of the parameter.
    pub r#type: Neo4jType,
    /// Description of the parameter.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    #[serde(deserialize_with = "string_lenient")]
    pub description: String,
}
