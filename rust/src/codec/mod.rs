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

//! Decoding and encoding between documents and a typed [`GraphModel`].
//!
//! Decoding accepts both the longhand form and its shorthands (a node's `label`, a property's
//! `key`, `unique` and `must_exist`), which are expanded so every form of the same model decodes
//! to the same model. Encoding writes the model as it stands: a decoded model is longhand, and
//! shorthand fields set by hand are written as-is, as the reference implementation does.
//!
//! ```no_run
//! # fn main() -> Result<(), Box<dyn std::error::Error>> {
//! use ontology_graph_spec::GraphSpec;
//! use ontology_graph_spec::validate::ValidationSet;
//!
//! let model = GraphSpec::decode(r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"movies"}"#)?;
//! let issues = model.validate(&ValidationSet::core());
//! println!("{} issues", issues.len());
//! let encoded = GraphSpec::Yaml.encode(&model)?;
//! # Ok(())
//! # }
//! ```

pub(crate) mod java_double;
pub(crate) mod json_writer;
pub(crate) mod schema;
pub(crate) mod yaml_quotes;
pub(crate) mod yaml_writer;

use crate::model::version::{self, GRAPH_SPEC_VERSIONS, LATEST, V1, V1_1, V1_2, V2_0, V3_0};
use crate::model::GraphModel;
use std::collections::HashMap;

/// Which format to decode from or encode to.
#[derive(Copy, Clone, Debug, PartialEq, Eq, Hash)]
#[non_exhaustive]
pub enum GraphSpec {
    /// JSON.
    Json,
    /// YAML.
    Yaml,
}

/// Detects which syntax a document is written in: a strict JSON parse decides it, anything that
/// doesn't parse as JSON is YAML.
#[must_use]
pub fn detect_document_format(content: &str) -> GraphSpec {
    match serde_json::from_str::<serde_json::Value>(content) {
        Ok(_) => GraphSpec::Json,
        Err(_) => GraphSpec::Yaml,
    }
}

impl GraphSpec {
    /// Decodes a document of either syntax into a model, expanding any shorthand. A strict JSON
    /// parse decides the syntax: a document that parses as JSON is JSON, anything else is YAML.
    /// To pin a syntax instead of detecting it, use [`decode_json`] or [`decode_yaml`].
    ///
    /// # Errors
    ///
    /// When the document isn't valid JSON or YAML, doesn't fit the model, or uses an unreleased
    /// schema url.
    pub fn decode(content: &str) -> Result<GraphModel, Error> {
        match detect_document_format(content) {
            GraphSpec::Json => decode_json(content),
            GraphSpec::Yaml => decode_yaml(content),
        }
    }

    /// Encodes a model as a document in this format. The model is written as it stands: a
    /// decoded model is longhand, shorthand fields set by hand are written as-is.
    ///
    /// # Errors
    ///
    /// When the model can't be encoded, e.g. its schema url isn't a released one.
    pub fn encode(&self, model: &GraphModel) -> Result<String, Error> {
        match self {
            GraphSpec::Json => encode_json(model),
            GraphSpec::Yaml => encode_yaml(model),
        }
    }

    /// Encodes a model as a document of an older released spec version, migrating it back from
    /// the latest one. Encoding as the latest version is the same as [`GraphSpec::encode`].
    ///
    /// # Errors
    ///
    /// When `version` isn't a released version, or the model uses something the older version
    /// can't express, such as mappings identified by columns, which 1.2.0 doesn't support.
    pub fn encode_to_version(&self, model: &GraphModel, version: &str) -> Result<String, Error> {
        let value = model_to_json_value_as(model, version)?;
        Ok(match self {
            GraphSpec::Json => json_writer::to_pretty_string(&value),
            GraphSpec::Yaml => {
                yaml_writer::write(&value, &yaml_writer::YamlPrintOptions::model_format())
            }
        })
    }
}

/// Decodes a JSON document into a model, expanding any shorthand. For documents of either
/// syntax, [`GraphSpec::decode`] detects the syntax itself.
///
/// # Errors
///
/// See [`GraphSpec::decode`].
pub fn decode_json(content: &str) -> Result<GraphModel, Error> {
    let value: serde_json::Value = serde_json::from_str(content).map_err(Error::Json)?;
    let mut model = migrated_model(value).map_err(|error| match error {
        MigrateError::Model(error) => Error::Json(error),
        MigrateError::Unsupported(error) => error,
    })?;
    expand(&mut model)?;
    Ok(model)
}

/// Decodes a YAML document into a model, expanding any shorthand. Plain scalars a standard
/// YAML parser would resolve to null or a boolean but the reference implementation reads as
/// strings, such as `Null` or `TRUE`, are read the same way here. For documents of either
/// syntax, [`GraphSpec::decode`] detects the syntax itself.
///
/// # Errors
///
/// See [`GraphSpec::decode`].
pub fn decode_yaml(content: &str) -> Result<GraphModel, Error> {
    let value: serde_json::Value = from_yaml_str(content)?;
    let mut model = migrated_model(value).map_err(|error| match error {
        MigrateError::Model(error) => Error::Json(error),
        MigrateError::Unsupported(error) => error,
    })?;
    expand(&mut model)?;
    Ok(model)
}

/// Encodes a model as a JSON document, pretty-printed with four-space indents. The model is
/// written as it stands, see [`GraphSpec::encode`].
///
/// # Errors
///
/// See [`GraphSpec::encode`].
pub fn encode_json(model: &GraphModel) -> Result<String, Error> {
    let value = model_to_json_value(model)?;
    Ok(json_writer::to_pretty_string(&value))
}

/// Encodes a model as a compact JSON document, keys in document order.
///
/// The same model as [`encode_json`] writes, without the pretty-printing.
///
/// # Errors
///
/// See [`GraphSpec::encode`].
pub fn encode_json_compact(model: &GraphModel) -> Result<String, Error> {
    let value = model_to_json_value(model)?;
    Ok(json_writer::to_compact_string(&value))
}

/// Decodes a YAML document into the JSON value it holds, without fitting the model.
///
/// The same plain-scalar reading as [`decode_yaml`] applies, so `Null` stays the string "Null".
/// For validating a document against the JSON Schema before decoding it into the model, or for
/// converting between the two syntaxes without a model.
///
/// # Errors
///
/// When the document isn't valid YAML.
pub fn yaml_to_json_value(content: &str) -> Result<serde_json::Value, Error> {
    from_yaml_str(content)
}

/// Reads a YAML document with the same plain-scalar reading every YAML entry point uses: the
/// re-quote pass first, so `Null` stays the string "Null" everywhere.
fn from_yaml_str<T: serde::de::DeserializeOwned>(content: &str) -> Result<T, Error> {
    let amended = yaml_quotes::requote_plain_scalars(content);
    serde_norway::from_str(&amended).map_err(Error::Yaml)
}

/// The ways a document violates the published JSON Schema.
#[cfg(feature = "schema-validation")]
pub use schema::SchemaViolations;

/// Checks a document against the published JSON Schema of the format.
///
/// The schema [`include_str`]s the repository's own `ontology-graph-spec.schema.json`, so it is
/// always the one this library reads. This is the structural gate: closed objects and enums,
/// required fields, types. The [`crate::validate`] sets are the semantic checks beyond it.
/// Both are needed for the whole contract, as the spec tests assert.
///
/// Available with the `schema-validation` feature.
///
/// # Errors
///
/// A [SchemaViolations] error, one line per violation, each naming where in the document.
#[cfg(feature = "schema-validation")]
pub fn validate_document_schema(value: &serde_json::Value) -> Result<(), SchemaViolations> {
    schema::validate_document(value)
}
/// Encodes a model as a YAML document, written exactly as the reference implementation writes
/// it. The model is written as it stands, see [`GraphSpec::encode`].
///
/// # Errors
///
/// See [`GraphSpec::encode`].
pub fn encode_yaml(model: &GraphModel) -> Result<String, Error> {
    let value = model_to_json_value(model)?;
    Ok(yaml_writer::write(
        &value,
        &yaml_writer::YamlPrintOptions::model_format(),
    ))
}

/// Why a document value couldn't be turned into a model.
enum MigrateError {
    /// The migrated value doesn't fit the model.
    Model(serde_json::Error),
    /// No migration path covers the document's version.
    Unsupported(Error),
}

/// Migrates the document value from its released version to the latest one, then reads it into
/// the model. A document without a readable schema url isn't migrated, so reading it reports
/// what is wrong with it.
fn migrated_model(mut value: serde_json::Value) -> Result<GraphModel, MigrateError> {
    if let Some(schema) = value.get("schema").and_then(serde_json::Value::as_str) {
        let version = schema_version(schema).map_err(MigrateError::Unsupported)?;
        migrate_value(&mut value, &version).map_err(MigrateError::Model)?;
    }
    serde_json::from_value(value).map_err(MigrateError::Model)
}

/// Rewrites a document value from `version` to the latest version, applying the migrations of
/// every step in between. The schema url is re-stamped separately, see [`expand`]. An error when
/// a deprecated target mapping property has no `column` to move.
fn migrate_value(value: &mut serde_json::Value, version: &str) -> Result<(), serde_json::Error> {
    if version == V1 || version == V1_1 || version == V1_2 {
        // 1.2.0 -> 2.0.0: a property's name becomes its id.
        let renames = migrate_property_names(value)?;
        migrate_property_references(value, &renames);
        // 1.2.0 -> 2.0.0: the deprecated mapping `key` moves to `identifying_properties`.
        for (base, mapping) in mappings_mut(value) {
            migrate_mapping_key(mapping);
            migrate_target_mapping(mapping, "from_node", "from_node_identifier", &base)?;
            migrate_target_mapping(mapping, "to_node", "to_node_identifier", &base)?;
        }
    }
    if version != LATEST && version != V3_0 {
        // 2.0.0 -> 3.0.0: the types removed in 3.0.0 become their closest remaining type.
        migrate_removed_types(value);
    }
    Ok(())
}

/// The closest remaining type for a type removed in 3.0.0, or the type itself.
fn replace_removed_type(type_name: &str) -> &str {
    match type_name {
        "FLOAT32" => "FLOAT",
        "LIST<FLOAT32>" => "LIST<FLOAT>",
        "INTEGER8" | "INTEGER16" | "INTEGER32" => "INTEGER",
        "LIST<INTEGER8>" | "LIST<INTEGER16>" | "LIST<INTEGER32>" => "LIST<INTEGER>",
        "LIST<ANY>" => "ANY",
        other => other,
    }
}

/// The type 2.0.0 and older have instead of `LIST<UUID>`, or the type itself.
fn replace_list_uuid(type_name: &str) -> &str {
    match type_name {
        "LIST<UUID>" => "LIST<STRING>",
        other => other,
    }
}

fn migrate_type_field(
    map: &mut serde_json::Map<String, serde_json::Value>,
    key: &str,
    replace: fn(&str) -> &str,
) {
    let Some(serde_json::Value::String(type_name)) = map.get(key) else {
        return;
    };
    let replacement = replace(type_name);
    if replacement != type_name {
        let replacement = serde_json::Value::String(replacement.to_owned());
        map.insert(key.to_owned(), replacement);
    }
}

/// Replaces the removed types in property `type` and in the `suggested` and `supported` types of
/// data source table columns. After mapping, `supported` is deduplicated keeping the first
/// occurrence.
fn migrate_removed_types(value: &mut serde_json::Value) {
    map_types(value, replace_removed_type);
}

/// Maps every property `type` and column `suggested` and `supported` type through `replace`,
/// deduplicating `supported` keeping the first occurrence.
fn map_types(value: &mut serde_json::Value, replace: fn(&str) -> &str) {
    for entity_type in ["nodes", "relationships"] {
        let Some(entities) = value
            .get_mut(entity_type)
            .and_then(serde_json::Value::as_object_mut)
        else {
            continue;
        };
        for entity in entities.values_mut() {
            let Some(properties) = entity
                .get_mut("properties")
                .and_then(serde_json::Value::as_object_mut)
            else {
                continue;
            };
            for property in properties.values_mut() {
                if let Some(property) = property.as_object_mut() {
                    migrate_type_field(property, "type", replace);
                }
            }
        }
    }
    let Some(tables) = value
        .get_mut("extensions")
        .and_then(|extensions| extensions.get_mut("data_source_tables"))
        .and_then(serde_json::Value::as_object_mut)
    else {
        return;
    };
    for table in tables.values_mut() {
        let Some(columns) = table
            .get_mut("columns")
            .and_then(serde_json::Value::as_array_mut)
        else {
            continue;
        };
        for column in columns
            .iter_mut()
            .filter_map(serde_json::Value::as_object_mut)
        {
            migrate_type_field(column, "suggested", replace);
            let Some(supported) = column
                .get_mut("supported")
                .and_then(serde_json::Value::as_array_mut)
            else {
                continue;
            };
            let mut seen = std::collections::HashSet::new();
            let old = std::mem::take(supported);
            for entry in old {
                match entry.as_str() {
                    Some(type_name) => {
                        let replacement = replace(type_name).to_owned();
                        if seen.insert(replacement.clone()) {
                            supported.push(serde_json::Value::String(replacement));
                        }
                    }
                    None => supported.push(entry),
                }
            }
        }
    }
}

/// Property id renames for every node and relationship, keyed by entity id.
#[derive(Default)]
struct PropertyRenames {
    nodes: HashMap<String, HashMap<String, String>>,
    relationships: HashMap<String, HashMap<String, String>>,
}

/// Re-keys each property by its `name`, which is the property id in 2.0.0. A name that is absent
/// or blank keeps the property id. Two properties whose names collide are an error.
fn migrate_property_names(
    value: &mut serde_json::Value,
) -> Result<PropertyRenames, serde_json::Error> {
    Ok(PropertyRenames {
        nodes: migrate_entity_properties(value, "nodes")?,
        relationships: migrate_entity_properties(value, "relationships")?,
    })
}

fn migrate_entity_properties(
    value: &mut serde_json::Value,
    entity_type: &str,
) -> Result<HashMap<String, HashMap<String, String>>, serde_json::Error> {
    let mut renames = HashMap::new();
    let Some(entities) = value
        .get_mut(entity_type)
        .and_then(serde_json::Value::as_object_mut)
    else {
        return Ok(renames);
    };
    for (entity_id, entity) in entities.iter_mut() {
        let Some(entity) = entity.as_object_mut() else {
            continue;
        };
        let Some(properties) = entity
            .get_mut("properties")
            .and_then(serde_json::Value::as_object_mut)
        else {
            continue;
        };
        let old = std::mem::take(properties);
        let mut rekeyed = serde_json::Map::new();
        let mut owners: HashMap<String, String> = HashMap::new();
        let mut rename: HashMap<String, String> = HashMap::new();
        for (property_id, mut property) in old {
            let Some(property_map) = property.as_object_mut() else {
                rekeyed.insert(property_id, property);
                continue;
            };
            let name = match property_map.get("name") {
                None => None,
                Some(serde_json::Value::String(name)) => Some(name.clone()),
                Some(serde_json::Value::Number(name)) => Some(name.to_string()),
                Some(serde_json::Value::Bool(name)) => Some(name.to_string()),
                Some(_) => None,
            };
            property_map.remove("name");
            let new_id = name
                .filter(|name| !name.trim().is_empty())
                .unwrap_or_else(|| property_id.clone());
            if let Some(previous) = owners.insert(new_id.clone(), property_id.clone()) {
                return Err(serde::de::Error::custom(format!(
                    "Properties '{previous}' and '{property_id}' on {entity_type} '{entity_id}' both use the name '{new_id}'"
                )));
            }
            if new_id != property_id {
                rename.insert(property_id.clone(), new_id.clone());
            }
            rekeyed.insert(new_id, property);
        }
        *properties = rekeyed;
        rekey_entity_references(entity, &rename);
        renames.insert(entity_id.clone(), rename);
    }
    Ok(renames)
}

fn rekey_entity_references(
    entity: &mut serde_json::Map<String, serde_json::Value>,
    renames: &HashMap<String, String>,
) {
    if renames.is_empty() {
        return;
    }
    if let Some(constraints) = entity
        .get_mut("constraints")
        .and_then(serde_json::Value::as_object_mut)
    {
        for constraint in constraints.values_mut() {
            if let Some(constraint) = constraint.as_object_mut() {
                rekey_property_list(constraint, renames);
            }
        }
    }
    if let Some(indexes) = entity
        .get_mut("extensions")
        .and_then(serde_json::Value::as_object_mut)
        .and_then(|extensions| extensions.get_mut("indexes"))
        .and_then(serde_json::Value::as_object_mut)
    {
        for index in indexes.values_mut() {
            if let Some(index) = index.as_object_mut() {
                rekey_property_list(index, renames);
            }
        }
    }
}

fn rekey_property_list(
    element: &mut serde_json::Map<String, serde_json::Value>,
    renames: &HashMap<String, String>,
) {
    if let Some(properties) = element
        .get_mut("properties")
        .and_then(serde_json::Value::as_array_mut)
    {
        rekey_array(properties, renames);
    }
}

fn rekey_array(values: &mut [serde_json::Value], renames: &HashMap<String, String>) {
    for value in values {
        if let Some(id) = value.as_str() {
            if let Some(new_id) = renames.get(id) {
                *value = serde_json::Value::String(new_id.clone());
            }
        }
    }
}

fn rekey_map_keys(
    map: &mut serde_json::Map<String, serde_json::Value>,
    renames: &HashMap<String, String>,
) {
    let old = std::mem::take(map);
    for (key, value) in old {
        let new_key = renames.get(&key).cloned().unwrap_or(key);
        map.insert(new_key, value);
    }
}

/// Rewrites every reference to a re-keyed property, before the mapping fields themselves move.
fn migrate_property_references(value: &mut serde_json::Value, renames: &PropertyRenames) {
    let relationship_nodes = relationship_nodes(value);
    for (_, mapping) in mappings_mut(value) {
        match mapping.get("type").and_then(serde_json::Value::as_str) {
            Some("NODE") => {
                let Some(entity_id) = mapping
                    .get("node")
                    .and_then(serde_json::Value::as_str)
                    .map(str::to_owned)
                else {
                    continue;
                };
                if let Some(rename) = renames.nodes.get(&entity_id) {
                    rekey_mapping(mapping, rename);
                }
            }
            Some("RELATIONSHIP") => {
                let Some(entity_id) = mapping
                    .get("relationship")
                    .and_then(serde_json::Value::as_str)
                    .map(str::to_owned)
                else {
                    continue;
                };
                if let Some(rename) = renames.relationships.get(&entity_id) {
                    rekey_mapping(mapping, rename);
                }
                let (from_node, to_node) = relationship_nodes
                    .get(&entity_id)
                    .cloned()
                    .unwrap_or_default();
                if let Some(rename) = renames.nodes.get(&from_node) {
                    rekey_target(mapping, "from_node", rename);
                    rekey_identifiers(mapping, "from_node_identifier", rename);
                }
                if let Some(rename) = renames.nodes.get(&to_node) {
                    rekey_target(mapping, "to_node", rename);
                    rekey_identifiers(mapping, "to_node_identifier", rename);
                }
            }
            _ => {}
        }
    }
}

fn relationship_nodes(value: &serde_json::Value) -> HashMap<String, (String, String)> {
    value
        .get("relationships")
        .and_then(serde_json::Value::as_object)
        .map(|relationships| {
            relationships
                .iter()
                .filter_map(|(id, relationship)| {
                    let relationship = relationship.as_object()?;
                    let from = relationship.get("from")?.get("node")?.as_str()?;
                    let to = relationship.get("to")?.get("node")?.as_str()?;
                    Some((
                        id.clone(),
                        (
                            from.trim_start_matches('#').to_owned(),
                            to.trim_start_matches('#').to_owned(),
                        ),
                    ))
                })
                .collect()
        })
        .unwrap_or_default()
}

fn rekey_mapping(
    mapping: &mut serde_json::Map<String, serde_json::Value>,
    renames: &HashMap<String, String>,
) {
    if renames.is_empty() {
        return;
    }
    if let Some(properties) = mapping
        .get_mut("properties")
        .and_then(serde_json::Value::as_object_mut)
    {
        rekey_map_keys(properties, renames);
    }
    for field in ["key", "identifying_properties"] {
        if let Some(properties) = mapping
            .get_mut(field)
            .and_then(serde_json::Value::as_array_mut)
        {
            rekey_array(properties, renames);
        }
    }
}

fn rekey_target(
    mapping: &mut serde_json::Map<String, serde_json::Value>,
    field: &str,
    renames: &HashMap<String, String>,
) {
    if renames.is_empty() {
        return;
    }
    if let Some(properties) = mapping
        .get_mut(field)
        .and_then(serde_json::Value::as_object_mut)
        .and_then(|target| target.get_mut("properties"))
        .and_then(serde_json::Value::as_object_mut)
    {
        rekey_map_keys(properties, renames);
    }
}

fn rekey_identifiers(
    mapping: &mut serde_json::Map<String, serde_json::Value>,
    field: &str,
    renames: &HashMap<String, String>,
) {
    if renames.is_empty() {
        return;
    }
    let Some(identifiers) = mapping
        .get_mut(field)
        .and_then(serde_json::Value::as_array_mut)
    else {
        return;
    };
    for identifier in identifiers {
        let Some(identifier) = identifier.as_object_mut() else {
            continue;
        };
        let Some(property) = identifier
            .get("node_property")
            .and_then(serde_json::Value::as_str)
            .map(str::to_owned)
        else {
            continue;
        };
        if let Some(new_id) = renames.get(&property) {
            identifier.insert(
                "node_property".to_owned(),
                serde_json::Value::String(new_id.clone()),
            );
        }
    }
}

/// Every mapping object in every list of the document's `extensions.data_source_mappings`, with
/// its JSON pointer.
fn mappings_mut(
    value: &mut serde_json::Value,
) -> impl Iterator<Item = (String, &mut serde_json::Map<String, serde_json::Value>)> {
    value
        .get_mut("extensions")
        .and_then(|extensions| extensions.get_mut("data_source_mappings"))
        .and_then(serde_json::Value::as_object_mut)
        .into_iter()
        .flat_map(|sets| sets.iter_mut())
        .filter_map(|(list_id, list)| Some((list_id, list.as_array_mut()?)))
        .flat_map(|(list_id, list)| {
            list.iter_mut().enumerate().map(move |(index, mapping)| {
                (
                    format!(
                        "/extensions/data_source_mappings/{}/{index}",
                        escape_pointer(list_id)
                    ),
                    mapping,
                )
            })
        })
        .filter_map(|(base, mapping)| Some((base, mapping.as_object_mut()?)))
}

fn escape_pointer(segment: &str) -> String {
    segment.replace('~', "~0").replace('/', "~1")
}

/// Removes the deprecated `key` of a node or relationship mapping, moving a non-empty one to
/// `identifying_properties` unless that is already set.
fn migrate_mapping_key(mapping: &mut serde_json::Map<String, serde_json::Value>) {
    if !matches!(
        mapping.get("type").and_then(serde_json::Value::as_str),
        Some("NODE" | "RELATIONSHIP")
    ) {
        return;
    }
    let Some(key) = mapping.get("key").filter(|key| key.is_array()).cloned() else {
        return;
    };
    mapping.remove("key");
    let non_empty = key.as_array().is_some_and(|key| !key.is_empty());
    if non_empty && !mapping.contains_key("identifying_properties") {
        mapping.insert("identifying_properties".to_owned(), key);
    }
}

/// Removes the deprecated `from_node` or `to_node` target mapping of a relationship mapping,
/// moving its properties to identifiers: one per property, in document order, with the label
/// dropped. Nothing moves when the identifiers are already set or the target has no properties.
/// An error when a property has no `column`, even when the identifiers are already set.
fn migrate_target_mapping(
    mapping: &mut serde_json::Map<String, serde_json::Value>,
    target: &str,
    identifiers: &str,
    base: &str,
) -> Result<(), serde_json::Error> {
    if mapping.get("type").and_then(serde_json::Value::as_str) != Some("RELATIONSHIP") {
        return Ok(());
    }
    let Some(target_mapping) = mapping.remove(target) else {
        return Ok(());
    };
    let mut entries = Vec::new();
    for (property, mapped) in target_mapping
        .get("properties")
        .and_then(serde_json::Value::as_object)
        .into_iter()
        .flatten()
    {
        let Some(mapped) = mapped.as_object() else {
            continue;
        };
        let path = format!(
            "{base}/{target}/properties/{}/column",
            escape_pointer(property)
        );
        let column = match mapped.get("column") {
            None | Some(serde_json::Value::Null) => {
                return Err(serde::de::Error::custom(format!(
                    "Missing required literal at {path}"
                )));
            }
            Some(serde_json::Value::String(column)) => column.clone(),
            Some(column @ (serde_json::Value::Number(_) | serde_json::Value::Bool(_))) => {
                column.to_string()
            }
            Some(_) => {
                return Err(serde::de::Error::custom(format!(
                    "Expected literal, found invalid type at {path}"
                )));
            }
        };
        let mut entry = serde_json::Map::new();
        entry.insert("node_property".to_owned(), property.clone().into());
        entry.insert("relationship_column".to_owned(), column.into());
        entries.push(serde_json::Value::Object(entry));
    }
    if !entries.is_empty() && !mapping.contains_key(identifiers) {
        mapping.insert(identifiers.to_owned(), serde_json::Value::Array(entries));
    }
    Ok(())
}

/// Brings a decoded model to the model the library works with: documents from older released
/// schema versions are re-stamped to the latest one (their content was already migrated, see
/// [`migrate_value`]), and any shorthand is expanded into its longhand form. An error means no
/// migration path covers the document's version.
fn expand(model: &mut GraphModel) -> Result<(), Error> {
    if let Some(latest) = migrated_schema_url(&model.schema)? {
        model.schema = latest;
    }
    model.longhand();
    Ok(())
}

/// The released graph spec version a schema url names, as migrations compare them. An error when
/// the url names an unreleased or unrelated version no migration path covers.
fn schema_version(schema: &str) -> Result<String, Error> {
    let version = version::parse_schema_version(schema).map_err(Error::Unsupported)?;
    let version = normalize_semver(&version);
    if GRAPH_SPEC_VERSIONS.contains(&version.as_str()) {
        Ok(version)
    } else {
        Err(Error::Unsupported(format!(
            "the schema url names version {version}, which this library can't migrate to the \
             latest version ({LATEST})"
        )))
    }
}

/// The latest schema url when [schema] names an older released graph spec version, so the
/// format of an older released version reads at the latest one. `None` when the model is already
/// at the latest version, or when [schema] contains the schema base but is not a released schema
/// url; the original url is kept for validation. An error when the url names an unrelated
/// version no migration path covers.
fn migrated_schema_url(schema: &str) -> Result<Option<String>, Error> {
    if schema_version(schema)? == LATEST
        || (schema.contains(version::SCHEMA_BASE) && !version::is_released_schema_url(schema))
    {
        return Ok(None);
    }
    Ok(Some(version::latest_schema_url()))
}

/// The version without its prerelease or build suffix, as migrations compare them: `1.1.0-rc.1`
/// is `1.1.0`.
fn normalize_semver(version: &str) -> String {
    let semver = version.split(['-', '+']).next().unwrap_or("");
    if semver.matches('.').count() > 1 {
        if let Some((head, _)) = semver.rsplit_once('.') {
            return format!("{head}.0");
        }
    }
    semver.to_owned()
}

/// Encodes a model as the JSON value of its document, keys in document order: the value
/// [encode_json](fn@encode_json) and [`encode_json_compact`] write. The model is written as it
/// stands, see [`GraphSpec::encode`].
///
/// # Errors
///
/// See [`GraphSpec::encode`].
pub fn model_to_json_value(model: &GraphModel) -> Result<serde_json::Value, Error> {
    let mut value = serde_json::to_value(model).map_err(Error::Json)?;
    if let Some(latest) = migrated_schema_url(&model.schema)? {
        value["schema"] = serde_json::Value::String(latest);
    }
    Ok(value)
}

/// The JSON value of the document of a model at a released spec version, migrating it back from
/// the latest one. See [`GraphSpec::encode_to_version`].
///
/// # Errors
///
/// See [`GraphSpec::encode_to_version`].
pub fn model_to_json_value_as(
    model: &GraphModel,
    version: &str,
) -> Result<serde_json::Value, Error> {
    let target = normalize_semver(version);
    if !GRAPH_SPEC_VERSIONS.contains(&target.as_str()) {
        return Err(Error::Unsupported(format!(
            "the version {target} isn't a released spec version"
        )));
    }
    let preserve_schema = model.schema.contains(version::SCHEMA_BASE)
        && !version::is_released_schema_url(&model.schema);
    let mut value = model_to_json_value(model)?;
    if LEGACY_DESCRIPTION_VERSIONS.contains(&target.as_str()) {
        truncate_descriptions(&mut value);
    }
    if target != LATEST {
        if target != V3_0 {
            // 3.0.0 added LIST<UUID>, which older versions read as LIST<STRING>.
            map_types(&mut value, replace_list_uuid);
            // 3.0.0 -> 2.0.0 changes nothing but the schema url; older versions also need 1.2.0.
            if target != V2_0 {
                downgrade_value(&mut value)?;
            }
        }
        value["schema"] = serde_json::Value::String(if preserve_schema {
            model.schema.clone()
        } else {
            version::schema_url(&target)
        });
    }
    Ok(value)
}

const LEGACY_DESCRIPTION_LENGTH: usize = 1024;

/// Versions whose description limit is [LEGACY_DESCRIPTION_LENGTH]. 3.1.0 raised it.
const LEGACY_DESCRIPTION_VERSIONS: [&str; 5] = [V1, V1_1, V1_2, V2_0, V3_0];

const DESCRIPTION_PATHS: [&[&str]; 7] = [
    &["nodes", "*", "description"],
    &["nodes", "*", "properties", "*", "description"],
    &["nodes", "*", "extensions", "tools", "*", "description"],
    &["relationships", "*", "description"],
    &["relationships", "*", "properties", "*", "description"],
    &[
        "relationships",
        "*",
        "extensions",
        "tools",
        "*",
        "description",
    ],
    &["extensions", "tools", "*", "description"],
];

fn truncate_descriptions(value: &mut serde_json::Value) {
    let Some(root) = value.as_object_mut() else {
        return;
    };
    for path in DESCRIPTION_PATHS {
        truncate_at(root, path);
    }
}

fn truncate_at(map: &mut serde_json::Map<String, serde_json::Value>, path: &[&str]) {
    let Some((key, rest)) = path.split_first() else {
        return;
    };
    if rest.is_empty() {
        let Some(serde_json::Value::String(text)) = map.get(*key) else {
            return;
        };
        let max = LEGACY_DESCRIPTION_LENGTH;
        if text.chars().count() > max {
            let truncated: String = text.chars().take(max).collect();
            map.insert((*key).to_owned(), serde_json::Value::String(truncated));
        }
    } else if *key == "*" {
        for child in map
            .values_mut()
            .filter_map(serde_json::Value::as_object_mut)
        {
            truncate_at(child, rest);
        }
    } else if let Some(child) = map.get_mut(*key).and_then(serde_json::Value::as_object_mut) {
        truncate_at(child, rest);
    }
}

/// Rewrites a latest version document value to 1.2.0, the reverse of [`migrate_value`]: the
/// identifying properties move back to `key` and the node identifiers to `from_node` and
/// `to_node` target mappings. An error when a mapping identifies by columns, which 1.2.0 can't
/// express.
fn downgrade_value(value: &mut serde_json::Value) -> Result<(), Error> {
    restore_property_names(value);
    reject_tools(value)?;
    for (base, mapping) in mappings_mut(value) {
        let relationship = match mapping.get("type").and_then(serde_json::Value::as_str) {
            Some("NODE") => false,
            Some("RELATIONSHIP") => true,
            _ => continue,
        };
        let order: Vec<String> = mapping.keys().cloned().collect();
        let columns = mapping.remove("identifying_columns");
        if columns
            .as_ref()
            .and_then(serde_json::Value::as_array)
            .is_some_and(|columns| !columns.is_empty())
        {
            return Err(Error::Unsupported(format!(
                "Mapping {base} identifies by columns, which 1.2.0 doesn't support"
            )));
        }
        mapping.remove("key");
        if let Some(properties) = mapping.remove("identifying_properties") {
            if properties
                .as_array()
                .is_some_and(|properties| !properties.is_empty())
            {
                mapping.insert("key".to_owned(), properties);
            }
        }
        if relationship {
            downgrade_identifiers(mapping, "from_node", &base)?;
            downgrade_identifiers(mapping, "to_node", &base)?;
        }
        restore_order(mapping, &order);
    }
    Ok(())
}

/// Writes each property's id as its `name`, the reverse of [`migrate_property_names`].
fn restore_property_names(value: &mut serde_json::Value) {
    for entity_type in ["nodes", "relationships"] {
        let Some(entities) = value
            .get_mut(entity_type)
            .and_then(serde_json::Value::as_object_mut)
        else {
            continue;
        };
        for entity in entities.values_mut() {
            let Some(properties) = entity
                .get_mut("properties")
                .and_then(serde_json::Value::as_object_mut)
            else {
                continue;
            };
            for (property_id, property) in properties.iter_mut() {
                let Some(property) = property.as_object_mut() else {
                    continue;
                };
                if !property.contains_key("name") {
                    property.insert(
                        "name".to_owned(),
                        serde_json::Value::String(property_id.clone()),
                    );
                }
            }
        }
    }
}

/// An error when the document has a tool, at the root, on a node or on a relationship, which
/// 1.2.0 can't express.
fn reject_tools(value: &serde_json::Value) -> Result<(), Error> {
    let first_tool = |owner: &serde_json::Value, base: &str| {
        let tools = owner.pointer("/extensions/tools")?.as_object()?;
        let id = tools.keys().next()?;
        Some(format!("{base}/extensions/tools/{}", escape_pointer(id)))
    };
    let mut found = first_tool(value, "");
    for collection in ["nodes", "relationships"] {
        for (id, owner) in value
            .get(collection)
            .and_then(serde_json::Value::as_object)
            .into_iter()
            .flatten()
        {
            if found.is_none() {
                found = first_tool(owner, &format!("/{collection}/{}", escape_pointer(id)));
            }
        }
    }
    match found {
        Some(pointer) => Err(Error::Unsupported(format!(
            "Tool {pointer} can't be expressed in 1.2.0"
        ))),
        None => Ok(()),
    }
}

/// Puts the remaining keys of a mapping back in their original order, followed by the keys the
/// downgrade added. Removing a key from a value map swaps the last key into its place, which would
/// otherwise reorder the mapping.
fn restore_order(mapping: &mut serde_json::Map<String, serde_json::Value>, order: &[String]) {
    let mut old = std::mem::take(mapping);
    for key in order {
        if let Some(value) = old.remove(key) {
            mapping.insert(key.clone(), value);
        }
    }
    for key in ["key", "from_node", "to_node"] {
        if let Some(value) = old.remove(key) {
            mapping.insert(key.to_owned(), value);
        }
    }
    mapping.extend(old);
}

/// Moves the node identifiers of one end of a relationship mapping to a target mapping with one
/// property per identifier.
fn downgrade_identifiers(
    mapping: &mut serde_json::Map<String, serde_json::Value>,
    target: &str,
    base: &str,
) -> Result<(), Error> {
    let identifiers = mapping.remove(&format!("{target}_identifier"));
    let mut properties = serde_json::Map::new();
    for identifier in identifiers
        .as_ref()
        .and_then(serde_json::Value::as_array)
        .into_iter()
        .flatten()
    {
        let property = identifier
            .get("node_property")
            .and_then(serde_json::Value::as_str);
        let column = identifier.get("relationship_column").cloned();
        let (Some(property), Some(column), None) =
            (property, column, identifier.get("node_column"))
        else {
            return Err(Error::Unsupported(format!(
                "Mapping {base} {target}_identifier identifies by a node column, which 1.2.0 doesn't support"
            )));
        };
        properties.insert(property.to_owned(), serde_json::json!({ "column": column }));
    }
    let end = if properties.is_empty() {
        serde_json::json!({})
    } else {
        serde_json::json!({ "properties": properties })
    };
    mapping.insert(target.to_owned(), end);
    Ok(())
}

/// What went wrong decoding or encoding a document.
#[derive(Debug)]
#[non_exhaustive]
pub enum Error {
    /// The JSON wasn't valid or didn't fit the model.
    Json(serde_json::Error),
    /// The YAML wasn't valid or didn't fit the model.
    Yaml(serde_norway::Error),
    /// The document can't be handled by this library, e.g. its schema url names an older version.
    Unsupported(String),
}

impl std::fmt::Display for Error {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Error::Json(error) => write!(f, "invalid JSON document: {error}"),
            Error::Yaml(error) => write!(f, "invalid YAML document: {error}"),
            Error::Unsupported(message) => write!(f, "{message}"),
        }
    }
}

impl std::error::Error for Error {
    fn source(&self) -> Option<&(dyn std::error::Error + 'static)> {
        match self {
            Error::Json(error) => Some(error),
            Error::Yaml(error) => Some(error),
            Error::Unsupported(_) => None,
        }
    }
}
