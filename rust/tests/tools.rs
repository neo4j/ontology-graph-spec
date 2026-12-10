// Tests for the tools extension: decoding, encoding, validation and the 1.2.0 migration.

use ontology_graph_spec::validate::ValidationSet;
use ontology_graph_spec::GraphSpec;

const SCHEMA: &str = "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json";

fn document(extensions: &str, node_tools: &str, relationship_tools: &str) -> String {
    format!(
        r#"{{"schema":"{SCHEMA}","version":"1","id":"t",
        "nodes":{{"person":{{"labels":{{"identifier":"Person"}},"extensions":{{"tools":{node_tools}}}}}}},
        "relationships":{{"knows":{{"type":"KNOWS","from":{{"node":"person"}},"to":{{"node":"person"}},
          "extensions":{{"tools":{relationship_tools}}}}}}},
        "extensions":{{"tools":{extensions}}}}}"#
    )
}

const TOOL: &str =
    r#"{"type":"CANONICAL_READ_QUERY","name":"n","description":"d","query":"RETURN 1"}"#;

#[test]
fn tools_decode_and_encode_in_order() {
    let json = format!(
        r#"{{"schema":"{SCHEMA}","version":"1","id":"t","extensions":{{"tools":{{"find":{{
        "parameters":{{"name":{{"description":"x","type":"LIST<STRING>"}},"other":{{"type":"INTEGER"}}}},
        "query":"q","description":"d","name":"n","type":"CANONICAL_WRITE_QUERY","extra":1}}}}}}}}"#
    );
    let model = GraphSpec::decode(&json).unwrap();
    let tool = &model.extensions.tools["find"];
    assert_eq!(tool.parameters["name"].description, "x");
    let encoded = GraphSpec::Json.encode(&model).unwrap();
    let positions: Vec<_> = [
        "\"type\": \"CANONICAL_WRITE_QUERY\"",
        "\"name\": \"n\"",
        "\"description\": \"d\"",
        "\"query\": \"q\"",
        "\"parameters\"",
    ]
    .iter()
    .map(|key| {
        encoded
            .find(key)
            .unwrap_or_else(|| panic!("{key} in {encoded}"))
    })
    .collect();
    assert!(
        positions.windows(2).all(|pair| pair[0] < pair[1]),
        "{encoded}"
    );
    // The empty parameter description is omitted, as is an empty parameters map.
    assert_eq!(encoded.matches("\"description\"").count(), 2, "{encoded}");
    let simple = GraphSpec::decode(&document(&format!(r#"{{"a":{TOOL}}}"#), "{}", "{}")).unwrap();
    let encoded = GraphSpec::Yaml.encode(&simple).unwrap();
    assert!(!encoded.contains("parameters"), "{encoded}");
    assert!(!encoded.contains("tools: {}"), "{encoded}");
    assert_eq!(GraphSpec::decode(&encoded).unwrap(), simple);
}

#[test]
fn tools_with_missing_fields_or_unknown_types_dont_decode() {
    for field in ["type", "name", "description", "query"] {
        let mut tool: serde_json::Value = serde_json::from_str(TOOL).unwrap();
        tool.as_object_mut().unwrap().remove(field);
        let json = document(&format!(r#"{{"a":{tool}}}"#), "{}", "{}");
        assert!(GraphSpec::decode(&json).is_err(), "missing {field}");
    }
    for tool in [
        r#"{"type":"READ","name":"n","description":"d","query":"q"}"#,
        r#"{"type":"CANONICAL_READ_QUERY","name":"n","description":"d","query":"q","parameters":{"p":{}}}"#,
        r#"{"type":"CANONICAL_READ_QUERY","name":"n","description":"d","query":"q","parameters":{"p":"STRING"}}"#,
        r#"{"type":"CANONICAL_READ_QUERY","name":"n","description":"d","query":"q","parameters":{"p":{"type":"NOPE"}}}"#,
    ] {
        let json = document(&format!(r#"{{"a":{tool}}}"#), "{}", "{}");
        assert!(GraphSpec::decode(&json).is_err(), "{tool}");
    }
}

fn issues(json: &str) -> Vec<(String, String, std::collections::BTreeMap<String, String>)> {
    GraphSpec::decode(json)
        .unwrap()
        .validate(&ValidationSet::core())
        .into_iter()
        .map(|issue| (issue.code, issue.path.unwrap_or_default(), issue.details))
        .collect()
}

#[test]
fn tool_ids_are_validated() {
    let ok = format!(r#"{{"a-b_9":{TOOL}}}"#);
    assert!(issues(&document(&ok, &ok, &ok)).is_empty());

    let bad = format!(r#"{{"a b":{TOOL}}}"#);
    let found = issues(&document(&bad, &bad, &bad));
    let paths: Vec<_> = found.iter().map(|(_, path, _)| path.as_str()).collect();
    assert_eq!(
        paths,
        [
            "/extensions/tools/a b",
            "/nodes/person/extensions/tools/a b",
            "/relationships/knows/extensions/tools/a b"
        ]
    );
    assert!(found
        .iter()
        .all(|(code, _, details)| code == "invalid_tool_id" && details["value"] == "a b"));

    let long = "t".repeat(65);
    let tools = format!(r#"{{"{long}":{TOOL}}}"#);
    assert_eq!(issues(&document(&tools, "{}", "{}")).len(), 1);
    let tools = format!(r#"{{"{}":{TOOL}}}"#, "é".repeat(2));
    assert_eq!(issues(&document(&tools, "{}", "{}")).len(), 1);
}

#[test]
fn tool_name_and_description_lengths_are_counted_in_code_points() {
    let name = "é".repeat(257);
    let description = "é".repeat(1025);
    let tool = format!(
        r#"{{"type":"CANONICAL_READ_QUERY","name":"{name}","description":"{description}","query":"q"}}"#
    );
    let found = issues(&document(&format!(r#"{{"t":{tool}}}"#), "{}", "{}"));
    assert_eq!(found.len(), 2);
    assert_eq!(found[0].0, "name_too_long");
    assert_eq!(found[0].1, "/extensions/tools/t/name");
    assert_eq!(found[0].2["length"], "257");
    assert_eq!(found[1].0, "description_too_long");
    assert_eq!(found[1].2["max"], "1024");
}

#[test]
fn tools_cant_be_migrated_to_1_2_0() {
    let tools = format!(r#"{{"a":{TOOL}}}"#);
    for (document, pointer) in [
        (document(&tools, "{}", "{}"), "/extensions/tools/a"),
        (
            document("{}", &tools, "{}"),
            "/nodes/person/extensions/tools/a",
        ),
        (
            document("{}", "{}", &tools),
            "/relationships/knows/extensions/tools/a",
        ),
    ] {
        let model = GraphSpec::decode(&document).unwrap();
        let error = GraphSpec::Json
            .encode_to_version(&model, "1.2.0")
            .unwrap_err()
            .to_string();
        assert!(
            error.contains(&format!("Tool {pointer} can't be expressed in 1.2.0")),
            "{error}"
        );
    }
    let model = GraphSpec::decode(&document("{}", "{}", "{}")).unwrap();
    GraphSpec::Json.encode_to_version(&model, "1.2.0").unwrap();
}

fn with_parameter_type(r#type: &str) -> String {
    let tool = format!(
        r#"{{"type":"CANONICAL_READ_QUERY","name":"n","description":"d","query":"q","parameters":{{"p":{{"type":"{type}"}}}}}}"#
    );
    document(&format!(r#"{{"t":{tool}}}"#), "{}", "{}")
}

#[test]
fn every_supported_parameter_type_decodes() {
    for r#type in [
        "STRING",
        "INTEGER",
        "FLOAT",
        "BOOLEAN",
        "LIST<STRING>",
        "LIST<INTEGER>",
        "LIST<FLOAT>",
        "LIST<BOOLEAN>",
    ] {
        let model = GraphSpec::decode(&with_parameter_type(r#type)).unwrap();
        assert_eq!(
            model.extensions.tools["t"].parameters["p"].r#type.as_str(),
            r#type
        );
    }
}

#[test]
fn parameter_types_outside_the_supported_subset_are_rejected() {
    for r#type in [
        "POINT",
        "LIST<POINT>",
        "DATE",
        "ANY",
        "LIST<ANY>",
        "VECTOR<FLOAT>",
        "FLOAT32",
        "INTEGER64",
    ] {
        let error = GraphSpec::decode(&with_parameter_type(r#type)).unwrap_err();
        assert!(error.to_string().contains(r#type), "{type}: {error}");
    }
}
