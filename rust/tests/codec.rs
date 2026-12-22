// Tests for the codec surface beyond the spec tests: format detection, the compact JSON form,
// converting YAML to the JSON value it holds, the model as a JSON value, and — with the
// `schema-validation` feature — the structural gate against the published JSON Schema.

use ontology_graph_spec::codec::{
    detect_document_format, encode_json_compact, model_to_json_value, yaml_to_json_value,
};
use ontology_graph_spec::GraphSpec;

const MODEL: &str = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"label":"Person","properties":{"name":{"type":"STRING"}}}}}"#;

#[test]
fn decode_auto_detects_the_syntax() {
    // The headline API: one call, no format check.
    let model = GraphSpec::decode(MODEL).unwrap();
    let yaml = concat!(
        "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\n",
        "version: \"1\"\n",
        "id: t\n",
        "nodes:\n",
        "  person:\n",
        "    label: Person\n",
        "    properties:\n",
        "      name: { type: STRING }\n",
    );
    assert_eq!(model, GraphSpec::decode(yaml).unwrap());
    // The pinned escape hatches give the same model.
    assert_eq!(model, ontology_graph_spec::decode_json(MODEL).unwrap());
    assert_eq!(model, ontology_graph_spec::decode_yaml(yaml).unwrap());
    // Detect reports the syntax for callers that need it (e.g. encoding back).
    assert_eq!(detect_document_format(MODEL), GraphSpec::Json);
    assert_eq!(detect_document_format(yaml), GraphSpec::Yaml);
}

#[test]
fn a_strict_json_parse_decides_the_syntax() {
    assert_eq!(detect_document_format(MODEL), GraphSpec::Json);
    // YAML that looks JSON-ish, with a JSON syntax error, is YAML.
    assert_eq!(
        detect_document_format(concat!(
            "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\n",
            "version: \"1\"\n",
            "id: t\n",
        )),
        GraphSpec::Yaml
    );
    assert_eq!(detect_document_format("{broken"), GraphSpec::Yaml);
}

#[test]
fn the_model_encodes_as_a_json_value_of_its_document() {
    let model = GraphSpec::decode(MODEL).unwrap();
    let value = model_to_json_value(&model).unwrap();
    // The longhand form, in document order, with the shorthand expanded.
    assert_eq!(
        value,
        serde_json::json!({
            "schema": "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json",
            "version": "1",
            "id": "t",
            "nodes": {"person": {"labels": {"identifier": "Person"}, "properties": {"name": {"type": "STRING"}}}}
        })
    );
    let compact = encode_json_compact(&model).unwrap();
    assert_eq!(compact, value.to_string());
    let _ = GraphSpec::Json.encode(&model).unwrap();
}

#[test]
fn compact_json_is_the_pretty_json_without_the_layout() {
    let model = GraphSpec::decode(MODEL).unwrap();
    let pretty = GraphSpec::Json.encode(&model).unwrap();
    let compact = encode_json_compact(&model).unwrap();
    assert_eq!(
        serde_json::from_str::<serde_json::Value>(&pretty).unwrap(),
        serde_json::from_str::<serde_json::Value>(&compact).unwrap()
    );
    assert!(!compact.contains('\n'));
    assert_eq!(
        compact,
        r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"labels":{"identifier":"Person"},"properties":{"name":{"type":"STRING"}}}}}"#
    );
}

#[test]
fn yaml_holds_the_same_json_value_the_model_decodes_from() {
    let yaml = concat!(
        "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\n",
        "version: \"1\"\n",
        "id: t\n",
        "nodes:\n",
        "  person:\n",
        "    label: Person\n",
        "    properties:\n",
        "      name: { type: STRING }\n",
    );
    let value = yaml_to_json_value(yaml).unwrap();
    let model = GraphSpec::decode(yaml).unwrap();
    assert_eq!(
        value,
        serde_json::json!({
            "schema": "https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json",
            "version": "1",
            "id": "t",
            "nodes": {"person": {"label": "Person", "properties": {"name": {"type": "STRING"}}}}
        })
    );
    // The document order survives, and the shorthand expanded by the model is still there in
    // the value: the value is the document, the model is the longhand form.
    assert_eq!(
        value["nodes"]["person"]
            .as_object()
            .unwrap()
            .keys()
            .collect::<Vec<_>>(),
        ["label", "properties"]
    );
    assert_eq!(
        model.nodes["person"].labels.identifier,
        Some("Person".to_owned())
    );
}

#[test]
fn yaml_to_json_reads_plain_scalars_like_the_model_does() {
    let yaml = "identifier: Null\nother: true\n";
    let value = yaml_to_json_value(yaml).unwrap();
    assert_eq!(value["identifier"], serde_json::json!("Null"));
    assert_eq!(value["other"], serde_json::json!(true));
}

#[test]
fn a_float_index_option_keeps_its_shortest_spelling() {
    // 1.1 as f32 widened to f64 is 1.100000023841858; the reference writes its Float as "1.1".
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"label":"Person","properties":{"embedding":{"type":"VECTOR<FLOAT32>","dimension":4}},"extensions":{"indexes":{"vec":{"type":"VECTOR","labels":["Person"],"properties":["embedding"],"options":{"type":"VECTOR","vector.default_search_expansion_factor":1.1}}}}}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    let encoded = GraphSpec::Json.encode(&model).unwrap();
    assert!(
        encoded.contains("\"vector.default_search_expansion_factor\": 1.1"),
        "{encoded}"
    );
    let yaml = GraphSpec::Yaml.encode(&model).unwrap();
    assert!(
        yaml.contains("vector.default_search_expansion_factor: 1.1"),
        "{yaml}"
    );
    // And it decodes back to the same model.
    assert_eq!(GraphSpec::decode(&encoded).unwrap(), model);
    assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
}

#[test]
fn an_empty_map_in_a_custom_list_stays_a_map() {
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","extensions":{"custom":{"items":[{}]}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    let yaml = GraphSpec::Yaml.encode(&model).unwrap();
    assert!(yaml.contains("- {}"), "{yaml}");
    assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
}

#[test]
fn control_characters_round_trip_through_yaml_escapes() {
    let json = "{\"schema\":\"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\",\"version\":\"1\",\"id\":\"t\",\"description\":\"a\\b\\f gone\",\"extensions\":{\"custom\":{\"key\\b\":\"v\"}}}";
    let model = GraphSpec::decode(json).unwrap();
    let yaml = GraphSpec::Yaml.encode(&model).unwrap();
    assert!(yaml.contains(r#""a\b\f gone""#), "{yaml}");
    assert!(yaml.contains(r#""key\b": "v""#), "{yaml}");
    assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
}

#[test]
fn non_finite_floats_fail_to_encode_instead_of_becoming_null() {
    // A custom value holding NaN: serde_json would silently write null, which decodes back as an
    // error. Fail with a useful message instead, in every encoder.
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","extensions":{"custom":{"x":1.0}}}"#;
    let mut model = GraphSpec::decode(json).unwrap();
    model.extensions.custom.insert(
        "x".into(),
        ontology_graph_spec::model::custom::CustomValue::Float(f64::NAN),
    );
    for spec in [GraphSpec::Json, GraphSpec::Yaml] {
        let error = spec.encode(&model).unwrap_err();
        assert!(error.to_string().contains("non-finite float"), "{error}");
    }

    // A non-finite index coordinate fails the same way.
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"place":{"label":"Place","properties":{"location":{"type":"POINT"}},"extensions":{"indexes":{"geo":{"type":"POINT","labels":["Place"],"properties":["location"],"options":{"type":"POINT"}}}}}}}"#;
    let mut model = GraphSpec::decode(json).unwrap();
    let indexes = &mut model.nodes.get_mut("place").unwrap().extensions.indexes;
    let options = indexes.get_mut("geo").unwrap().options.as_mut().unwrap();
    let ontology_graph_spec::model::index_option::IndexOption::Point(point) = options else {
        panic!("point options")
    };
    point.wgs84_min[0] = f64::INFINITY;
    let error = GraphSpec::Json.encode(&model).unwrap_err();
    assert!(error.to_string().contains("non-finite float"), "{error}");
}

#[test]
fn explicit_null_in_a_non_nullable_string_field_is_an_error() {
    // `~`, `null` and an empty value must not silently become the strings "~"/"null"/"".
    for yaml in [
        "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\nversion: \"1\"\nid: ~\n",
        "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\nversion: \"1\"\nid: t\ndescription: null\n",
    ] {
        let error = GraphSpec::decode(yaml).unwrap_err();
        assert!(error.to_string().contains("not null"), "{error}");
    }
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":null}"#;
    let error = GraphSpec::decode(json).unwrap_err();
    assert!(error.to_string().contains("not null"), "{error}");
}

#[test]
fn unquoted_scalars_coerce_to_strings_everywhere() {
    // The reference's lenient decoding reads column: 2024 as "2024", including inside mappings
    // and index options.
    let yaml = concat!(
        "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\n",
        "version: 1\n",
        "id: t\n",
        "nodes:\n",
        "  person: { label: Person, properties: { id: { type: INTEGER } } }\n",
        "extensions:\n",
        "  data_source_tables:\n",
        "    people: { source: local, columns: [ { name: 2024 } ] }\n",
        "  data_source_mappings:\n",
        "    import:\n",
        "      - type: NODE\n",
        "        node: person\n",
        "        table: people\n",
        "        id: 1\n",
        "        properties:\n",
        "          id: { column: 2024 }\n",
    );
    let model = GraphSpec::decode(yaml).unwrap();
    assert_eq!(model.version, "1");
    let table = &model.extensions.data_source_tables["people"];
    assert_eq!(table.columns[0].name, "2024");
    let mapping = &model.extensions.data_source_mappings["import"][0];
    let ontology_graph_spec::model::mapping::Mapping::Node(node) = mapping else {
        panic!("node mapping")
    };
    assert_eq!(node.properties["id"].column, "2024");
}

#[test]
fn numeric_scalars_keep_a_decimal_point_for_integral_floats() {
    // `version: 1.0` reads as "1.0", not "1". The exact original spelling (e.g. "1e3") is lost
    // at the serde boundary; integral floats keep the common spelling.
    let yaml = "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\nversion: 1.0\nid: t\n";
    assert_eq!(GraphSpec::decode(yaml).unwrap().version, "1.0");
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":1.0,"id":"t"}"#;
    assert_eq!(GraphSpec::decode(json).unwrap().version, "1.0");
    // Non-integral floats coerce to their shortest spelling.
    let yaml = "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\nversion: 1.5\nid: t\n";
    assert_eq!(GraphSpec::decode(yaml).unwrap().version, "1.5");
}

#[test]
fn a_non_finite_display_coordinate_fails_to_encode() {
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"label":"Person","extensions":{"display":{"x":0.0,"y":0.0}}}}}"#;
    let mut model = GraphSpec::decode(json).unwrap();
    model
        .nodes
        .get_mut("person")
        .unwrap()
        .extensions
        .display
        .as_mut()
        .unwrap()
        .x = f64::NAN;
    let error = GraphSpec::Json.encode(&model).unwrap_err();
    assert!(error.to_string().contains("non-finite float"), "{error}");
}

#[test]
fn extreme_floats_encode_as_the_reference_writes_them() {
    // Java's Double.toString picks scientific notation outside exponents [-3, 7): the reference
    // writes 1.2345678E7 and 1.0E-5, and so must both encoders.
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","extensions":{"custom":{"big":12345678.0,"small":0.00001,"plain":4.5,"whole":40.0}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    let pretty = GraphSpec::Json.encode(&model).unwrap();
    assert!(pretty.contains("\"big\": 1.2345678E7"), "{pretty}");
    assert!(pretty.contains("\"small\": 1.0E-5"), "{pretty}");
    assert!(pretty.contains("\"plain\": 4.5"), "{pretty}");
    assert!(pretty.contains("\"whole\": 40.0"), "{pretty}");
    let compact = encode_json_compact(&model).unwrap();
    assert!(compact.contains("\"big\":1.2345678E7"), "{compact}");
    let yaml = GraphSpec::Yaml.encode(&model).unwrap();
    assert!(yaml.contains("big: 1.2345678E7"), "{yaml}");
    assert!(yaml.contains("small: 1.0E-5"), "{yaml}");
    // A whole float keeps its `.0` in YAML too.
    assert!(yaml.contains("whole: 40.0"), "{yaml}");
    // And everything decodes back to the same model.
    assert_eq!(GraphSpec::decode(&pretty).unwrap(), model);
    assert_eq!(GraphSpec::decode(&compact).unwrap(), model);
    assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
}

#[test]
fn custom_values_nested_past_the_depth_limit_fail_to_encode() {
    use ontology_graph_spec::model::custom::CustomValue;
    // 129 levels of lists and of maps: decodable input is capped at 128, so caller-built values
    // deeper than that must fail to encode.
    for build in [
        (|depth: usize| {
            let mut value = CustomValue::Integer(1);
            for _ in 0..depth {
                value = CustomValue::List(vec![value]);
            }
            value
        }) as fn(usize) -> CustomValue,
        (|depth: usize| {
            let mut value = CustomValue::Integer(1);
            for _ in 0..depth {
                value = CustomValue::Map([("x".to_owned(), value)].into_iter().collect());
            }
            value
        }),
    ] {
        let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","extensions":{"custom":{"x":1}}}"#;
        let mut model = GraphSpec::decode(json).unwrap();
        model.extensions.custom.insert("x".into(), build(128));
        assert!(GraphSpec::Json.encode(&model).is_ok(), "128 levels encode");
        model.extensions.custom.insert("x".into(), build(129));
        let error = GraphSpec::Json.encode(&model).unwrap_err();
        assert!(
            error.to_string().contains("nested more than 128"),
            "{error}"
        );
    }
}

#[test]
fn an_escaped_enum_value_decodes() {
    // STR\u0049NG is STRING: JSON escapes must not break enum decoding.
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"label":"Person","properties":{"name":{"type":"STR\u0049NG"}}}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    assert_eq!(
        model.nodes["person"].properties["name"].r#type.to_string(),
        "STRING"
    );
    // And from an owned Value, where no borrow is possible at all.
    let value: serde_json::Value = serde_json::from_str(json).unwrap();
    let model: ontology_graph_spec::GraphModel = serde_json::from_value(value).unwrap();
    assert_eq!(
        model.nodes["person"].properties["name"].r#type.to_string(),
        "STRING"
    );
}

#[cfg(feature = "schema-validation")]
mod schema_validation {
    use super::*;
    use ontology_graph_spec::codec::validate_document_schema;

    #[test]
    fn accepts_a_valid_document() {
        let value: serde_json::Value = serde_json::from_str(MODEL).unwrap();
        assert!(validate_document_schema(&value).is_ok());
    }

    #[test]
    fn rejects_unknown_keys_and_bad_shapes() {
        // The schema closes every object: an unknown key is a violation, where the model decode
        // ignores it, as the reference implementation does.
        let value: serde_json::Value = serde_json::from_str(
            r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"labell":"Person"}}}"#,
        )
        .unwrap();
        let errors = validate_document_schema(&value).unwrap_err();
        assert!(
            errors.0.iter().any(|error| error.contains("labell")),
            "{errors:?}"
        );

        // A required root field missing.
        let value: serde_json::Value =
            serde_json::from_str(r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1"}"#)
                .unwrap();
        assert!(!validate_document_schema(&value).unwrap_err().0.is_empty());

        // An unknown constraint type.
        let value: serde_json::Value = serde_json::from_str(
            r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json","version":"1","id":"t","nodes":{"person":{"constraints":{"c":{"type":"EXISTS_ALWAYS","properties":["x"]}}}}}"#,
        )
        .unwrap();
        let errors = validate_document_schema(&value).unwrap_err();
        assert!(
            errors.0.iter().any(|error| error.contains("EXISTS_ALWAYS")),
            "{errors:?}"
        );
    }

    #[test]
    fn the_yaml_syntax_validates_through_the_json_value() {
        let yaml = yaml_to_json_value(
            "schema: https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\nversion: \"1\"\nid: t\n",
        )
        .unwrap();
        assert!(validate_document_schema(&yaml).is_ok());
    }
}

const MAPPED: &str = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/%V%/schema.json","version":"1","id":"t","nodes":{"person":{"label":"Person","properties":{"id":{"type":"STRING"}}}},"extensions":{"data_source_mappings":{"load":[{"type":"NODE","node":"person","table":"people","properties":{"id":{"column":"id"}},"key":["id"]},{"type":"RELATIONSHIP","relationship":"knows","table":"people","from_node":{},"to_node":{},"key":["since"]},{"type":"NODE","node":"empty","table":"people","properties":{},"key":[]},{"type":"NODE","node":"both","table":"people","properties":{},"identifying_properties":["a"],"key":["b"]}]}}}"#;

fn mapping_keys(model: &ontology_graph_spec::model::GraphModel) -> Vec<Vec<String>> {
    use ontology_graph_spec::model::mapping::Mapping;
    model.extensions.data_source_mappings["load"]
        .iter()
        .map(|mapping| match mapping {
            Mapping::Node(node) => node.identifying_properties.clone(),
            Mapping::Relationship(rel) => rel.identifying_properties.clone(),
            _ => panic!("unexpected mapping"),
        })
        .collect()
}

fn strings(values: &[&str]) -> Vec<String> {
    values.iter().map(|value| (*value).to_owned()).collect()
}

#[test]
fn mapping_key_migrates_to_identifying_properties_before_2_0_0() {
    for version in ["1.0.0", "1.1.0", "1.2.0", "1.2.5"] {
        let json = MAPPED.replace("%V%", version);
        let expected = vec![
            strings(&["id"]),
            strings(&["since"]),
            vec![],
            strings(&["a"]),
        ];
        assert_eq!(
            mapping_keys(&GraphSpec::decode(&json).unwrap()),
            expected,
            "{version}"
        );
        let model = GraphSpec::decode(&json).unwrap();
        let expected_schema = if version == "1.2.5" {
            format!("https://neo4j.com/docs/ontology-graph-spec/{version}/schema.json")
        } else {
            "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json".to_owned()
        };
        assert_eq!(model.schema, expected_schema);
        // YAML documents are migrated the same way.
        let yaml = GraphSpec::Yaml.encode(&model).unwrap();
        assert!(!yaml.contains("key:"), "{yaml}");
        assert!(yaml.contains(r#"identifying_properties: ["id"]"#), "{yaml}");
        assert_eq!(mapping_keys(&GraphSpec::decode(&yaml).unwrap()), expected);
        let yaml_old = format!(
            "schema: https://neo4j.com/docs/ontology-graph-spec/{version}/schema.json\nversion: 1\nid: t\nextensions:\n  data_source_mappings:\n    load:\n      - type: NODE\n        node: person\n        table: people\n        properties: {{}}\n        key: [id]\n"
        );
        assert_eq!(
            mapping_keys(&GraphSpec::decode(&yaml_old).unwrap()),
            vec![strings(&["id"])]
        );
    }
}

const TARGETS: &str = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/%V%/schema.json","version":"1","id":"t","extensions":{"data_source_mappings":{"load":[{"type":"RELATIONSHIP","relationship":"knows","table":"t","from_node":{"label":"Person","properties":{"id":{"column":"a"},"name":{"column":"b"}}},"to_node":{"label":"Person","properties":{"id":{"column":"c"}}}},{"type":"RELATIONSHIP","relationship":"empty","table":"t","from_node":{"label":"Person"},"to_node":{"properties":{"id":{"column":"c"}}},"to_node_identifier":[{"node_column":"x","relationship_column":"y"}]}]}}}"#;

fn relationship_mappings(
    model: &ontology_graph_spec::model::GraphModel,
) -> Vec<&ontology_graph_spec::model::mapping::RelationshipMapping> {
    use ontology_graph_spec::model::mapping::Mapping;
    model.extensions.data_source_mappings["load"]
        .iter()
        .map(|mapping| match mapping {
            Mapping::Relationship(rel) => rel,
            _ => panic!("unexpected mapping"),
        })
        .collect()
}

#[test]
fn property_names_become_the_property_id_and_references_follow() {
    let json = r#"{
      "schema":"https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json","version":"1","id":"t",
      "nodes":{"n":{"labels":{"identifier":"Person"},
        "properties":{"p0":{"type":"STRING","name":"email"},"id":{"type":"INTEGER","name":"personId"}},
        "constraints":{"c":{"type":"UNIQUE","properties":["p0"]}},
        "extensions":{"indexes":{"i":{"type":"RANGE","labels":["Person"],"properties":["p0"]}}}}},
      "relationships":{"r":{"type":"KNOWS","from":{"node":"n"},"to":{"node":"n"},
        "properties":{"r0":{"type":"DATE","name":"since"}},
        "constraints":{"rc":{"type":"EXISTS","properties":["r0"]}}}},
      "extensions":{"data_source_mappings":{"load":[
        {"type":"NODE","node":"n","table":"t","properties":{"p0":{"column":"email"},"id":{"column":"id"}},"key":["id"]},
        {"type":"RELATIONSHIP","relationship":"r","table":"rt","properties":{"r0":{"column":"since"}},
          "from_node":{"properties":{"id":{"column":"from_id"}}},"to_node":{"properties":{"id":{"column":"to_id"}}}}
      ]}}
    }"#;
    let model = GraphSpec::decode(json).unwrap();

    let node = &model.nodes["n"];
    assert!(node.properties.contains_key("email"));
    assert!(node.properties.contains_key("personId"));
    assert!(!node.properties.contains_key("p0"));
    assert_eq!(node.constraints["c"].properties, ["email"]);
    assert_eq!(node.extensions.indexes["i"].properties, ["email"]);

    let relationship = &model.relationships["r"];
    assert!(relationship.properties.contains_key("since"));
    assert_eq!(relationship.constraints["rc"].properties, ["since"]);

    use ontology_graph_spec::model::mapping::Mapping;
    let node_mapping = match &model.extensions.data_source_mappings["load"][0] {
        Mapping::Node(mapping) => mapping,
        _ => panic!("expected a node mapping"),
    };
    assert!(node_mapping.properties.contains_key("email"));
    assert!(node_mapping.properties.contains_key("personId"));
    assert_eq!(node_mapping.identifying_properties, ["personId"]);

    let relationship_mapping = match &model.extensions.data_source_mappings["load"][1] {
        Mapping::Relationship(mapping) => mapping,
        _ => panic!("expected a relationship mapping"),
    };
    assert!(relationship_mapping.properties.contains_key("since"));
    assert_eq!(
        relationship_mapping.from_node_identifier[0]
            .node_property
            .as_deref(),
        Some("personId")
    );
    assert_eq!(
        relationship_mapping.to_node_identifier[0]
            .node_property
            .as_deref(),
        Some("personId")
    );
}

#[test]
fn a_blank_property_name_keeps_the_property_id() {
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json","version":"1","id":"t","nodes":{"a":{"properties":{"id":{"type":"STRING","name":"  "}}}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    assert!(model.nodes["a"].properties.contains_key("id"));
}

#[test]
fn a_scalar_property_name_becomes_the_property_id() {
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json","version":"1","id":"t","nodes":{"a":{"properties":{"p0":{"type":"STRING","name":123}}}}}"#;
    let model = GraphSpec::decode(json).unwrap();
    assert!(model.nodes["a"].properties.contains_key("123"));
}

#[test]
fn property_names_that_collide_fail_to_migrate() {
    let json = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json","version":"1","id":"t","nodes":{"a":{"properties":{"a":{"type":"STRING","name":"b"},"b":{"type":"STRING"}}}}}"#;
    let error = GraphSpec::decode(json).unwrap_err().to_string();
    assert!(error.contains("both use the name"), "{error}");
}

#[test]
fn property_names_are_written_as_the_property_id() {
    let model = GraphSpec::decode(&reverse_document(IDENTIFIED)).unwrap();
    let encoded = GraphSpec::Json.encode_to_version(&model, "1.2.0").unwrap();
    let compact = encoded.replace(' ', "");
    assert!(compact.contains(r#""name":"id""#), "{encoded}");
}

#[test]
fn target_mappings_migrate_to_identifiers_before_2_0_0() {
    use ontology_graph_spec::model::mapping::IdentifierMapping;
    let property = |p: &str, c: &str| IdentifierMapping {
        node_property: Some(p.to_owned()),
        node_column: None,
        relationship_column: c.to_owned(),
    };
    for version in ["1.0.0", "1.2.0"] {
        let model = GraphSpec::decode(&TARGETS.replace("%V%", version)).unwrap();
        let rels = relationship_mappings(&model);
        assert_eq!(
            rels[0].from_node_identifier,
            vec![property("id", "a"), property("name", "b")]
        );
        assert_eq!(rels[0].to_node_identifier, vec![property("id", "c")]);
        assert!(rels[1].from_node_identifier.is_empty());
        assert_eq!(
            rels[1].to_node_identifier,
            vec![IdentifierMapping {
                node_property: None,
                node_column: Some("x".to_owned()),
                relationship_column: "y".to_owned()
            }]
        );
        let yaml = GraphSpec::Yaml.encode(&model).unwrap();
        assert!(!yaml.contains("from_node:"), "{yaml}");
        assert!(
            yaml.contains(r#"- { node_property: "id", relationship_column: "a" }"#),
            "{yaml}"
        );
        assert!(
            yaml.contains(r#"- { node_column: "x", relationship_column: "y" }"#),
            "{yaml}"
        );
        assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
        let json = GraphSpec::Json.encode(&model).unwrap();
        assert_eq!(GraphSpec::decode(&json).unwrap(), model);
    }
}

#[test]
fn target_mapping_property_without_a_column_fails_to_migrate() {
    let document = |extra: &str| {
        format!(
            r#"{{"schema":"https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json","version":"1","id":"t","extensions":{{"data_source_mappings":{{"load":[{{"type":"RELATIONSHIP","relationship":"knows","table":"t","from_node":{{"properties":{{"id":{{}}}}}}{extra}}}]}}}}}}"#
        )
    };
    for extra in [
        "",
        r#","from_node_identifier":[{"node_property":"id","relationship_column":"a"}]"#,
    ] {
        let error = GraphSpec::decode(&document(extra)).unwrap_err().to_string();
        assert!(
            error.contains(
                "Missing required literal at /extensions/data_source_mappings/load/0/from_node/properties/id/column"
            ),
            "{error}"
        );
    }
}

fn reverse_document(mappings: &str) -> String {
    format!(
        r#"{{"schema":"https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json","version":"1","id":"test","nodes":{{"a":{{"properties":{{"id":{{"type":"STRING"}}}}}}}},"relationships":{{"r":{{"type":"R","from":{{"node":"a"}},"to":{{"node":"a"}}}}}},"extensions":{{"data_source_mappings":{{"load":[{mappings}]}}}}}}"#
    )
}

const IDENTIFIED: &str = r#"{"type":"NODE","node":"a","table":"t","properties":{"id":{"column":"id"}},"identifying_properties":["id"]},{"type":"RELATIONSHIP","relationship":"r","table":"rt","from_node_identifier":[{"node_property":"id","relationship_column":"from_id"}],"to_node_identifier":[{"node_property":"id","relationship_column":"to_id"}]}"#;

#[test]
fn identifiers_move_back_to_key_and_target_mappings() {
    let model = GraphSpec::decode(&reverse_document(IDENTIFIED)).unwrap();
    let encoded = GraphSpec::Json.encode_to_version(&model, "1.2.0").unwrap();
    assert!(encoded.contains("/1.2.0/schema.json"), "{encoded}");
    assert!(encoded.contains("\"key\""), "{encoded}");
    assert!(encoded.contains("\"from_node\""), "{encoded}");
    assert!(encoded.contains("\"to_node\""), "{encoded}");
    assert!(!encoded.contains("identifying_properties"), "{encoded}");
    assert!(!encoded.contains("from_node_identifier"), "{encoded}");
    // A 1.2.0 document reads back as the same model.
    assert_eq!(GraphSpec::decode(&encoded).unwrap(), model);
    let yaml = GraphSpec::Yaml.encode_to_version(&model, "1.2.0").unwrap();
    assert_eq!(GraphSpec::decode(&yaml).unwrap(), model);
}

#[test]
fn encodes_to_older_and_latest_versions() {
    let model = GraphSpec::decode(&reverse_document(IDENTIFIED)).unwrap();
    let old = GraphSpec::Json.encode_to_version(&model, "1.0.0").unwrap();
    assert!(old.contains("/1.0.0/schema.json"), "{old}");
    assert_eq!(
        GraphSpec::Json.encode_to_version(&model, "3.0.0").unwrap(),
        GraphSpec::Json
            .encode(&model)
            .unwrap()
            .replace("/3.1.0/", "/3.0.0/")
    );
    assert!(GraphSpec::Json.encode_to_version(&model, "1.3.0").is_err());
}

#[test]
fn mappings_unsupported_by_1_2_0_cant_be_migrated() {
    for mapping in [
        r#"{"type":"NODE","node":"a","table":"t","properties":{},"identifying_columns":["id"]}"#,
        r#"{"type":"RELATIONSHIP","relationship":"r","table":"rt","from_node_identifier":[{"node_column":"id","relationship_column":"from_id"}]}"#,
    ] {
        let model = GraphSpec::decode(&reverse_document(mapping)).unwrap();
        assert!(
            GraphSpec::Json.encode_to_version(&model, "1.2.0").is_err(),
            "{mapping}"
        );
    }
}

const REMOVED_TYPES: &str = r#"{"schema":"https://neo4j.com/docs/ontology-graph-spec/%V%/schema.json","version":"1","id":"t","nodes":{"n":{"labels":{"identifier":"N"},"properties":{"a":{"type":"FLOAT32"},"b":{"type":"LIST<FLOAT32>"},"c":{"type":"INTEGER8"},"d":{"type":"INTEGER16"},"e":{"type":"INTEGER32"},"f":{"type":"LIST<INTEGER8>"},"g":{"type":"LIST<INTEGER16>"},"h":{"type":"LIST<INTEGER32>"},"i":{"type":"LIST<ANY>"},"j":{"type":"VECTOR<FLOAT32>","dimension":4},"k":{"type":"STRING"}}}},"extensions":{"data_source_tables":{"t":{"source":"local","columns":[{"name":"x","suggested":"INTEGER16","supported":["INTEGER8","INTEGER","FLOAT32","STRING","FLOAT","INTEGER32"]},{"name":"y","suggested":"LIST<FLOAT32>","supported":["LIST<ANY>","ANY"]}]}}}}"#;

fn removed_types_document(version: &str) -> String {
    REMOVED_TYPES.replace("%V%", version)
}

fn removed_types_expected(value: &serde_json::Value) {
    let properties = &value["nodes"]["n"]["properties"];
    let types: Vec<&str> = "abcdefghijk"
        .chars()
        .map(|key| {
            properties[key.to_string()]["type"]
                .as_str()
                .unwrap_or("ANY")
        })
        .collect();
    assert_eq!(
        types,
        [
            "FLOAT",
            "LIST<FLOAT>",
            "INTEGER",
            "INTEGER",
            "INTEGER",
            "LIST<INTEGER>",
            "LIST<INTEGER>",
            "LIST<INTEGER>",
            "ANY",
            "VECTOR<FLOAT32>",
            "STRING"
        ]
    );
    let columns = &value["extensions"]["data_source_tables"]["t"]["columns"];
    assert_eq!(columns[0]["suggested"], "INTEGER");
    assert_eq!(
        columns[0]["supported"],
        serde_json::json!(["INTEGER", "FLOAT", "STRING"])
    );
    assert_eq!(columns[1]["suggested"], "LIST<FLOAT>");
    assert_eq!(columns[1]["supported"], serde_json::json!(["ANY"]));
}

#[test]
fn removed_types_are_replaced_when_upgrading_from_2_0_0_and_1_2_0() {
    for version in ["2.0.0", "1.2.0"] {
        let model = GraphSpec::decode(&removed_types_document(version)).unwrap();
        assert_eq!(
            model.schema, "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json",
            "{version}"
        );
        removed_types_expected(&model_to_json_value(&model).unwrap());
        // YAML documents migrate the same way.
        let yaml = GraphSpec::Yaml
            .encode_to_version(&model, version)
            .unwrap_or_else(|error| panic!("{version}: {error}"));
        assert_eq!(GraphSpec::decode(&yaml).unwrap(), model, "{version}");
    }
}

#[test]
fn encodes_to_2_0_0_and_1_2_0_with_the_replaced_types() {
    let model = GraphSpec::decode(&removed_types_document("2.0.0")).unwrap();
    let as_2_0 = GraphSpec::Json.encode_to_version(&model, "2.0.0").unwrap();
    assert!(as_2_0.contains("/2.0.0/schema.json"), "{as_2_0}");
    assert!(!as_2_0.contains("\"name\": \"a\""), "{as_2_0}");
    removed_types_expected(&serde_json::from_str(&as_2_0).unwrap());
    let as_1_2 = GraphSpec::Json.encode_to_version(&model, "1.2.0").unwrap();
    assert!(as_1_2.contains("/1.2.0/schema.json"), "{as_1_2}");
    assert!(as_1_2.contains("\"name\": \"a\""), "{as_1_2}");
    assert_eq!(GraphSpec::decode(&as_1_2).unwrap(), model);
    assert_eq!(GraphSpec::decode(&as_2_0).unwrap(), model);
}

fn list_uuid_document(nodes: &str, relationships: &str, tables: &str) -> String {
    format!(
        r#"{{"schema":"https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json","version":"1","id":"t","nodes":{{"person":{{"labels":{{"identifier":"Person"}},"properties":{nodes}}}}},"relationships":{{"knows":{{"type":"KNOWS","from":{{"node":"person"}},"to":{{"node":"person"}},"properties":{relationships}}}}},"extensions":{{"data_source_tables":{{"t":{{"source":"local","columns":{tables}}}}}}}}}"#
    )
}

#[test]
fn list_uuid_round_trips_in_the_latest_version() {
    let json = list_uuid_document(
        r#"{"ids":{"type":"LIST<UUID>"}}"#,
        r#"{}"#,
        r#"[{"name":"x","suggested":"LIST<UUID>","supported":["LIST<UUID>"]}]"#,
    );
    let model = GraphSpec::decode(&json).unwrap();
    let encoded = GraphSpec::Json.encode(&model).unwrap();
    assert!(encoded.contains("\"LIST<UUID>\""), "{encoded}");
    assert_eq!(GraphSpec::decode(&encoded).unwrap(), model);
}

#[test]
fn list_uuid_becomes_list_string_when_encoding_to_older_versions() {
    let json = list_uuid_document(
        r#"{"ids":{"type":"LIST<UUID>"},"id":{"type":"UUID"}}"#,
        r#"{"ids":{"type":"LIST<UUID>"}}"#,
        r#"[{"name":"x","suggested":"LIST<UUID>","supported":["LIST<UUID>","LIST<STRING>","UUID"]},{"name":"y","suggested":"STRING","supported":["STRING","LIST<UUID>"]}]"#,
    );
    let model = GraphSpec::decode(&json).unwrap();
    for version in ["2.0.0", "1.2.0"] {
        let encoded = GraphSpec::Json.encode_to_version(&model, version).unwrap();
        assert!(!encoded.contains("LIST<UUID>"), "{version}: {encoded}");
        let value: serde_json::Value = serde_json::from_str(&encoded).unwrap();
        let node = &value["nodes"]["person"]["properties"];
        assert_eq!(node["ids"]["type"], "LIST<STRING>", "{version}");
        assert_eq!(node["id"]["type"], "UUID", "{version}");
        assert_eq!(
            value["relationships"]["knows"]["properties"]["ids"]["type"], "LIST<STRING>",
            "{version}"
        );
        let columns = &value["extensions"]["data_source_tables"]["t"]["columns"];
        assert_eq!(columns[0]["suggested"], "LIST<STRING>", "{version}");
        assert_eq!(
            columns[0]["supported"],
            serde_json::json!(["LIST<STRING>", "UUID"]),
            "{version}"
        );
        assert_eq!(columns[1]["suggested"], "STRING", "{version}");
        assert_eq!(
            columns[1]["supported"],
            serde_json::json!(["STRING", "LIST<STRING>"]),
            "{version}"
        );
    }
    assert!(GraphSpec::Json
        .encode_to_version(&model, "3.0.0")
        .unwrap()
        .contains("LIST<UUID>"));
}

#[test]
fn documents_without_list_uuid_still_encode_to_2_0_0() {
    let document = list_uuid_document(
        r#"{"ids":{"type":"UUID"}}"#,
        "{}",
        r#"[{"name":"x","suggested":"UUID","supported":["STRING"]}]"#,
    );
    let model = GraphSpec::decode(&document).unwrap();
    let encoded = GraphSpec::Json.encode_to_version(&model, "2.0.0").unwrap();
    assert!(encoded.contains("/2.0.0/schema.json"), "{encoded}");
}

#[test]
fn downgrade_truncates_nested_descriptions_to_the_old_limit() {
    let long = "a".repeat(1025);
    let emoji = "\u{1F600}".repeat(1025);
    let document = serde_json::json!({
        "schema": "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json",
        "version": "1",
        "id": "test",
        "description": long,
        "nodes": {
            "n": {
                "labels": { "identifier": "N" },
                "description": long,
                "properties": { "p": { "type": "STRING", "description": emoji } },
                "extensions": {
                    "tools": {
                        "t": {
                            "type": "CANONICAL_READ_QUERY",
                            "name": "Tool",
                            "description": long,
                            "query": "RETURN 1"
                        }
                    }
                }
            }
        },
        "relationships": {
            "r": {
                "type": "R",
                "from": { "node": "n" },
                "to": { "node": "n" },
                "description": long,
                "properties": { "p": { "type": "STRING", "description": long } },
                "extensions": {
                    "tools": {
                        "t": {
                            "type": "CANONICAL_READ_QUERY",
                            "name": "Rel tool",
                            "description": long,
                            "query": "RETURN 1"
                        }
                    }
                }
            }
        },
        "extensions": {
            "tools": {
                "root": {
                    "type": "CANONICAL_READ_QUERY",
                    "name": "Root",
                    "description": long,
                    "query": "RETURN 1"
                }
            }
        }
    });
    let model = GraphSpec::decode(&document.to_string()).unwrap();
    let encoded = GraphSpec::Json.encode_to_version(&model, "3.0.0").unwrap();
    let value: serde_json::Value = serde_json::from_str(&encoded).unwrap();
    let expected = "a".repeat(1024);

    assert_eq!(
        value["schema"],
        "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json"
    );
    assert_eq!(value["description"], long);
    assert_eq!(value["nodes"]["n"]["description"], expected);
    assert_eq!(
        value["nodes"]["n"]["properties"]["p"]["description"],
        "\u{1F600}".repeat(1024)
    );
    assert_eq!(
        value["nodes"]["n"]["extensions"]["tools"]["t"]["description"],
        expected
    );
    assert_eq!(value["relationships"]["r"]["description"], expected);
    assert_eq!(
        value["relationships"]["r"]["properties"]["p"]["description"],
        expected
    );
    assert_eq!(
        value["relationships"]["r"]["extensions"]["tools"]["t"]["description"],
        expected
    );
    assert_eq!(
        value["extensions"]["tools"]["root"]["description"],
        expected
    );
}

#[test]
fn upgrading_from_3_0_0_keeps_descriptions_and_stamps_the_latest_version() {
    let description = "a".repeat(1024);
    let document = serde_json::json!({
        "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
        "version": "1",
        "id": "test",
        "description": description.clone(),
        "nodes": {
            "n": {
                "labels": { "identifier": "N" },
                "description": description.clone(),
                "properties": { "p": { "type": "STRING", "description": description.clone() } }
            }
        }
    });
    let model = GraphSpec::decode(&document.to_string()).unwrap();
    let value = model_to_json_value(&model).unwrap();

    assert_eq!(
        value["schema"],
        "https://neo4j.com/docs/ontology-graph-spec/3.1.0/schema.json"
    );
    assert_eq!(value["description"], description);
    assert_eq!(value["nodes"]["n"]["description"], description);
    assert_eq!(
        value["nodes"]["n"]["properties"]["p"]["description"],
        description
    );
}

#[test]
fn encode_to_older_versions_preserves_invalid_schema_urls() {
    for schema in [
        "https://neo4j.com/docs/ontology-graph-spec/3.0.5/schema.json",
        "https://neo4j.com/docs/ontology-graph-spec/3.1.5/schema.json",
    ] {
        let document = serde_json::json!({
            "schema": schema,
            "version": "1",
            "id": "test"
        });
        let model = GraphSpec::decode(&document.to_string()).unwrap();
        let encoded = GraphSpec::Json.encode_to_version(&model, "3.0.0").unwrap();
        let value: serde_json::Value = serde_json::from_str(&encoded).unwrap();

        assert_eq!(value["schema"], schema);
    }
}
