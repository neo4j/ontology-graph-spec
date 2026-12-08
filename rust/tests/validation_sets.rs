// Tests for the validators the spec test cases don't reach: every set beyond `core`, the schema
// url check, and the dependency tree that decides which validators run.
//
// Each case builds the smallest model that triggers the issue, mirroring how the spec test cases
// probe the `core` set, and asserts the issue codes and paths the reference implementation emits.

use ontology_graph_spec::model::GraphModel;
use ontology_graph_spec::validate::{Issue, ValidationSet};

/// Decodes a model with the given body: the standard schema, version and id wrapped around
/// whatever the case needs. The body is a JSON object of the model's content, e.g.
/// `{"nodes": {...}}`.
fn model(body: &str) -> GraphModel {
    let inner = &body[body.find('{').unwrap() + 1..body.rfind('}').unwrap()];
    let json = format!(
        "{{\"schema\":\"https://neo4j.com/docs/ontology-graph-spec/1.1.0/schema.json\",\
         \"version\":\"1\",\"id\":\"test\",{inner}}}"
    );
    ontology_graph_spec::GraphSpec::decode(&json)
        .unwrap_or_else(|error| panic!("decoding model: {error}\n{json}"))
}

/// Decodes a model as written, header included.
fn raw_model(json: &str) -> GraphModel {
    ontology_graph_spec::GraphSpec::decode(json)
        .unwrap_or_else(|error| panic!("decoding model: {error}\n{json}"))
}

/// The codes and paths of the issues, in order, for asserting.
fn codes_and_paths(issues: &[Issue]) -> Vec<(String, String)> {
    issues
        .iter()
        .map(|issue| {
            (
                issue.code.clone(),
                issue.path.clone().unwrap_or_else(|| "<null>".to_owned()),
            )
        })
        .collect()
}

fn validate(body: &str, set: &ValidationSet) -> Vec<(String, String)> {
    codes_and_paths(&model(body).validate(set))
}

#[test]
fn schema_url() {
    // A document with an unrecognized schema url fails to decode, as it does in the reference
    // implementation; the validator catches the case where such a model is built in code.
    let issues = GraphModel {
        schema: "https://example.com/schema.json".to_owned(),
        version: "1".to_owned(),
        id: "t".to_owned(),
        ..Default::default()
    }
    .validate(&ValidationSet::core());
    assert_eq!(
        codes_and_paths(&issues),
        [("invalid_schema_url".to_owned(), "/schema".to_owned())]
    );

    // Trailing slashes and a missing schema.json are tolerated, surrounding whitespace is not,
    // and documents from older released versions are read at the latest one, their schema
    // re-stamped.
    for (schema, expected) in [
        ("https://neo4j.com/docs/ontology-graph-spec/1.3.0/", None),
        ("https://neo4j.com/docs/ontology-graph-spec/1.3.0", None),
        (
            "https://neo4j.com/docs/ontology-graph-spec/1.0.0/schema.json",
            Some("https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json"),
        ),
    ] {
        let json = format!("{{\"schema\":\"{schema}\",\"version\":\"1\",\"id\":\"t\"}}");
        let model = raw_model(&json);
        assert_eq!(model.schema, expected.unwrap_or(schema));
        assert!(
            model.validate(&ValidationSet::core()).is_empty(),
            "no issues for {schema}"
        );
    }

    // Surrounding whitespace is an issue, though the version still parses.
    let schema = " https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json ";
    let json = format!("{{\"schema\":\"{schema}\",\"version\":\"1\",\"id\":\"t\"}}");
    let model = raw_model(&json);
    let issues = model.validate(&ValidationSet::core());
    assert!(
        issues
            .iter()
            .any(|issue| issue.code == "invalid_schema_url"),
        "whitespace-padded schema url is invalid: {issues:?}"
    );
}

#[test]
fn labelled() {
    assert_eq!(
        validate("{\"nodes\":{\"person\":{}}}", &ValidationSet::labelled()),
        [(
            "missing_node_identifier_label".to_owned(),
            "/nodes/person/labels/identifier".to_owned()
        )]
    );

    assert_eq!(
        validate(
            "{\"relationships\":{\"knows\":{\"type\":\"  \",\"from\":{},\"to\":{}}}}",
            &ValidationSet::labelled()
        ),
        [
            (
                "missing_relationship_type".to_owned(),
                "/relationships/knows/type".to_owned()
            ),
            (
                "missing_relationship_from".to_owned(),
                "/relationships/knows/from/node".to_owned()
            ),
            (
                "missing_relationship_to".to_owned(),
                "/relationships/knows/to/node".to_owned()
            ),
        ]
    );
}

#[test]
fn consistent_schema() {
    // Empty and duplicate property names on nodes and relationships.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{
                \"a\":{\"type\":\"STRING\",\"name\":\"same\"},
                \"b\":{\"type\":\"STRING\",\"name\":\"same\"},
                \"c\":{\"type\":\"STRING\"}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            (
                "missing_property_name".to_owned(),
                "/nodes/person/properties/c/name".to_owned()
            ),
            (
                "duplicate_property_name".to_owned(),
                "/nodes/person/properties/a/name".to_owned()
            ),
            (
                "duplicate_property_name".to_owned(),
                "/nodes/person/properties/b/name".to_owned()
            ),
        ]
    );

    assert_eq!(
        validate(
            "{\"relationships\":{\"knows\":{\"type\":\"KNOWS\",\"from\":{},\"to\":{},\"properties\":{
                \"a\":{\"type\":\"STRING\"},\"b\":{\"type\":\"STRING\",\"name\":\"x\"},\"c\":{\"type\":\"STRING\",\"name\":\"x\"}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            ("missing_property_name".to_owned(), "/relationships/knows/properties/a/name".to_owned()),
            ("duplicate_property_name".to_owned(), "/relationships/knows/properties/b/name".to_owned()),
            ("duplicate_property_name".to_owned(), "/relationships/knows/properties/c/name".to_owned()),
        ]
    );

    // Indexes and constraints without properties. This set requires every property to carry a
    // name, so the properties are named.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},
                \"properties\":{\"name\":{\"type\":\"STRING\",\"name\":\"name\"}},
                \"extensions\":{\"indexes\":{\"empty\":{\"type\":\"RANGE\",\"labels\":[\"Person\"],\"properties\":[]}}},
                \"constraints\":{\"none\":{\"type\":\"KEY\",\"properties\":[]}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            ("missing_node_index_properties".to_owned(), "/nodes/person/extensions/indexes/empty/properties".to_owned()),
            ("missing_node_constraint_properties".to_owned(), "/nodes/person/constraints/none/properties".to_owned()),
        ]
    );

    assert_eq!(
        validate(
            "{\"relationships\":{\"knows\":{\"type\":\"KNOWS\",\"from\":{},\"to\":{},
                \"properties\":{\"since\":{\"type\":\"DATE\",\"name\":\"since\"}},
                \"extensions\":{\"indexes\":{\"empty\":{\"type\":\"RANGE\",\"properties\":[]}}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [(
            "missing_relationship_index_properties".to_owned(),
            "/relationships/knows/extensions/indexes/empty/properties".to_owned()
        )]
    );

    // Duplicated constraint property sets: same type on the same properties, or any type when
    // composite.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{
                \"name\":{\"type\":\"STRING\",\"name\":\"name\"},\"age\":{\"type\":\"INTEGER\",\"name\":\"age\"}},
                \"constraints\":{
                    \"one\":{\"type\":\"UNIQUE\",\"properties\":[\"name\",\"age\"]},
                    \"two\":{\"type\":\"KEY\",\"properties\":[\"name\",\"age\"]}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            ("duplicate_node_constraint_property_set".to_owned(), "/nodes/person/constraints/one/properties".to_owned()),
            ("duplicate_node_constraint_property_set".to_owned(), "/nodes/person/constraints/two/properties".to_owned()),
        ]
    );

    assert_eq!(
        validate(
            "{\"relationships\":{\"knows\":{\"type\":\"KNOWS\",\"from\":{},\"to\":{},\"properties\":{
                \"since\":{\"type\":\"DATE\",\"name\":\"since\"},\"rating\":{\"type\":\"FLOAT\",\"name\":\"rating\"}},
                \"constraints\":{
                    \"one\":{\"type\":\"UNIQUE\",\"properties\":[\"since\",\"rating\"]},
                    \"two\":{\"type\":\"KEY\",\"properties\":[\"rating\",\"since\"]}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            ("duplicate_relationship_constraint_property_set".to_owned(), "/relationships/knows/constraints/one/properties".to_owned()),
            ("duplicate_relationship_constraint_property_set".to_owned(), "/relationships/knows/constraints/two/properties".to_owned()),
        ]
    );

    // An existence constraint conflicts with a composite constraint covering its property.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{
                \"name\":{\"type\":\"STRING\",\"name\":\"name\"},\"age\":{\"type\":\"INTEGER\",\"name\":\"age\"}},
                \"constraints\":{
                    \"exists_name\":{\"type\":\"EXISTS\",\"properties\":[\"name\"]},
                    \"composite\":{\"type\":\"KEY\",\"properties\":[\"name\",\"age\"]}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [(
            "node_existence_composite_conflict".to_owned(),
            "/nodes/person/constraints/exists_name".to_owned()
        )]
    );

    // Index and constraint names must be unique across the whole model.
    assert_eq!(
        validate(
            "{\"nodes\":{
                \"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{\"name\":{\"type\":\"STRING\",\"name\":\"name\"}},
                    \"constraints\":{\"by_name\":{\"type\":\"KEY\",\"properties\":[\"name\"],\"name\":\"shared\"}}},
                \"other\":{\"labels\":{\"identifier\":\"Other\"},\"properties\":{\"id\":{\"type\":\"STRING\",\"name\":\"id\"}},
                    \"extensions\":{\"indexes\":{\"by_id\":{\"type\":\"RANGE\",\"labels\":[\"Other\"],\"properties\":[\"id\"],\"name\":\"shared\"}}}}}}",
            &ValidationSet::consistent_schema()
        ),
        [
            ("duplicate_index_or_constraint_name".to_owned(), "/nodes/person/constraints/by_name/name".to_owned()),
            ("duplicate_index_or_constraint_name".to_owned(), "/nodes/other/extensions/indexes/by_id/name".to_owned()),
        ]
    );
}

#[test]
fn mappable() {
    // Node mappings without a key.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{\"id\":{\"type\":\"STRING\"}}}},
             \"extensions\":{\"data_source_tables\":{\"people\":{\"source\":\"local\",\"columns\":[{\"name\":\"id\"}]}},
             \"data_source_mappings\":{\"load\":[{\"type\":\"NODE\",\"node\":\"person\",\"table\":\"people\",
                 \"properties\":{\"id\":{\"column\":\"id\"}}}]}}}",
            &ValidationSet::mappable()
        ),
        [(
            "missing_node_mapping_key".to_owned(),
            "/extensions/data_source_mappings/load/0/identifying_properties".to_owned()
        )]
    );

    // Identifying columns satisfy the mapping key check, and duplicates in either list are found.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{\"id\":{\"type\":\"STRING\"}}}},
             \"extensions\":{\"data_source_tables\":{\"people\":{\"source\":\"local\",\"columns\":[{\"name\":\"id\"}]}},
             \"data_source_mappings\":{\"load\":[{\"type\":\"NODE\",\"node\":\"person\",\"table\":\"people\",
                 \"properties\":{},\"identifying_columns\":[\"id\"]}]}}}",
            &ValidationSet::mappable()
        ),
        []
    );
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{\"id\":{\"type\":\"STRING\"}}}},
             \"relationships\":{\"knows\":{\"type\":\"KNOWS\",\"from\":{},\"to\":{},\"properties\":{\"p\":{\"type\":\"STRING\"}}}},
             \"extensions\":{\"data_source_mappings\":{\"load\":[
                 {\"type\":\"NODE\",\"node\":\"person\",\"table\":\"people\",\"properties\":{},
                  \"identifying_properties\":[\"id\",\"id\"],\"identifying_columns\":[\"c\",\"c\"]},
                 {\"type\":\"RELATIONSHIP\",\"relationship\":\"knows\",\"table\":\"people\",\"from_node\":{},\"to_node\":{},
                  \"identifying_properties\":[\"p\",\"p\"],\"identifying_columns\":[\"c\",\"c\"]}]}}}",
            &ValidationSet::core()
        )
        .into_iter()
        .filter(|(code, _)| code.starts_with("duplicate_") && code.ends_with("_mapping_key"))
        .collect::<Vec<_>>(),
        [
            ("duplicate_node_mapping_key".to_owned(), "/extensions/data_source_mappings/load/0/identifying_properties/1".to_owned()),
            ("duplicate_node_mapping_key".to_owned(), "/extensions/data_source_mappings/load/0/identifying_columns/1".to_owned()),
            ("duplicate_relationship_mapping_key".to_owned(), "/extensions/data_source_mappings/load/1/identifying_properties/1".to_owned()),
            ("duplicate_relationship_mapping_key".to_owned(), "/extensions/data_source_mappings/load/1/identifying_columns/1".to_owned()),
        ]
    );

    // Mapping dependency problems: duplicate ids, unknown, self, and one in another list. The id
    // issues come first, then the dependency issues in mapping order.
    assert_eq!(
        validate(
            "{\"extensions\":{\"data_source_mappings\":{\"load\":[
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 1\",\"id\":\"dup\",\"depends_on\":\"gone\"},
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 2\",\"id\":\"dup\"},
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 3\",\"id\":\"self\",\"depends_on\":\"self\"},
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 4\",\"depends_on\":\"elsewhere\"}],
             \"other\":[{\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 5\",\"id\":\"elsewhere\"}]}}}",
            &ValidationSet::mappable()
        ),
        [
            ("mapping_id_duplicate".to_owned(), "/extensions/data_source_mappings/load/1/id".to_owned()),
            ("mapping_depends_on_unknown".to_owned(), "/extensions/data_source_mappings/load/0/depends_on".to_owned()),
            ("mapping_depends_on_self".to_owned(), "/extensions/data_source_mappings/load/2/depends_on".to_owned()),
            ("mapping_depends_on_other_list".to_owned(), "/extensions/data_source_mappings/load/3/depends_on".to_owned()),
        ]
    );

    assert_eq!(
        validate(
            "{\"extensions\":{\"data_source_mappings\":{\"load\":[
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 1\",\"id\":\"a\",\"depends_on\":\"b\"},
                {\"type\":\"QUERY\",\"table\":\"t\",\"query\":\"select 2\",\"id\":\"b\",\"depends_on\":\"a\"}]}}}",
            &ValidationSet::mappable()
        ),
        [(
            "mapping_dependency_cycle".to_owned(),
            "/extensions/data_source_mappings/load/0/depends_on".to_owned()
        )]
    );

    // Table column names: missing, duplicated, and a missing type outside local tables.
    assert_eq!(
        validate(
            "{\"extensions\":{\"data_source_tables\":{
                \"cloud\":{\"source\":\"sql/postgres\",\"columns\":[
                    {\"name\":\"\"},{\"name\":\"dup\"},{\"name\":\"dup\",\"supported\":[\"STRING\"]}]},
                \"local\":{\"source\":\"local\",\"columns\":[{\"name\":\"\"},{\"name\":\"ok\"}]}}}}",
            &ValidationSet::mappable()
        ),
        [
            ("missing_table_column_name".to_owned(), "/extensions/data_source_tables/cloud/columns/0/name".to_owned()),
            ("missing_table_column_name".to_owned(), "/extensions/data_source_tables/local/columns/0/name".to_owned()),
            ("duplicate_table_column_name".to_owned(), "/extensions/data_source_tables/cloud/columns/1/name".to_owned()),
            ("duplicate_table_column_name".to_owned(), "/extensions/data_source_tables/cloud/columns/2/name".to_owned()),
            ("missing_table_column_supported_type".to_owned(), "/extensions/data_source_tables/cloud/columns/0/supported".to_owned()),
            ("missing_table_column_supported_type".to_owned(), "/extensions/data_source_tables/cloud/columns/1/supported".to_owned()),
        ]
    );
}

#[test]
fn bulk_importable() {
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Per:son\"},\"properties\":{
                \"id\":{\"type\":\"STRING\"},\"num\":{\"type\":\"FLOAT\"}}}},
             \"relationships\":{\"knows\":{\"type\":\"KN=OWS\",\"from\":{},\"to\":{}}},
             \"extensions\":{\"data_source_tables\":{\"people\":{\"source\":\"local\",\"columns\":[{\"name\":\"id\"}]}},
             \"data_source_mappings\":{\"load\":[{\"type\":\"NODE\",\"node\":\"person\",\"table\":\"people\",
                 \"properties\":{\"id\":{\"column\":\"id\"}},\"key\":[\"num\"]}]}}}",
            &ValidationSet::bulk_importable()
        ),
        [
            ("invalid_node_label_token".to_owned(), "/nodes/person/labels/identifier".to_owned()),
            ("invalid_relationship_type_token".to_owned(), "/relationships/knows/type".to_owned()),
            ("invalid_node_mapping_key_type".to_owned(), "/extensions/data_source_mappings/load/0/identifying_properties/0".to_owned()),
        ]
    );

    // Composite constraint properties must be STRING or INTEGER for bulk import.
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{
                \"name\":{\"type\":\"STRING\"},\"when\":{\"type\":\"DATE\"}},
                \"constraints\":{\"composite\":{\"type\":\"KEY\",\"properties\":[\"name\",\"when\"]}}}}}",
            &ValidationSet::bulk_importable()
        ),
        [(
            "invalid_node_composite_constraint_property_type".to_owned(),
            "/nodes/person/constraints/composite".to_owned()
        )]
    );
}

#[test]
fn well_constrained() {
    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},
                \"properties\":{\"name\":{\"type\":\"STRING\"}},
                \"constraints\":{\"name_key\":{\"type\":\"KEY\",\"properties\":[\"name\"]}}}},
             \"relationships\":{\"knows\":{\"type\":\"KNOWS\",\"from\":{},\"to\":{},
                \"properties\":{\"since\":{\"type\":\"DATE\"}},
                \"constraints\":{\"since_key\":{\"type\":\"KEY\",\"properties\":[\"since\"]},
                    \"since_exists\":{\"type\":\"EXISTS\",\"properties\":[\"since\"]}}}}}",
            &ValidationSet::well_constrained()
        ),
        [(
            "redundant_relationship_constraint_key_overlap".to_owned(),
            "/relationships/knows/constraints/since_exists".to_owned()
        ),]
    );

    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"}}}}",
            &ValidationSet::well_constrained()
        ),
        [
            (
                "missing_node_properties".to_owned(),
                "/nodes/person/properties".to_owned()
            ),
            (
                "missing_node_constraint_coverage".to_owned(),
                "/nodes/person/constraints".to_owned()
            ),
        ]
    );

    assert_eq!(
        validate(
            "{\"nodes\":{\"person\":{\"labels\":{\"identifier\":\"Person\"},\"properties\":{
                \"name\":{\"type\":\"STRING\"}},
                \"constraints\":{\"name_key\":{\"type\":\"KEY\",\"properties\":[\"name\"]},
                    \"name_exists\":{\"type\":\"EXISTS\",\"properties\":[\"name\"]}}}}}",
            &ValidationSet::well_constrained()
        ),
        [(
            "redundant_node_constraint_key_overlap".to_owned(),
            "/nodes/person/constraints/name_exists".to_owned()
        )]
    );
}

#[test]
fn dependent_validators_are_skipped_when_their_dependency_finds_issues() {
    // The type and existence constraint checks depend on the constraint property check: when that
    // finds a missing property, the dependent checks don't run, so their issues aren't repeated.
    let issues = model(
        "{\"nodes\":{\"person\":{\"properties\":{\"name\":{\"type\":\"STRING\"}},
            \"constraints\":{\"bad_type\":{\"type\":\"PROPERTY_TYPE\",\"properties\":[\"missing\"]}}}}}",
    )
    .validate(&ValidationSet::core());
    assert_eq!(
        codes_and_paths(&issues),
        [(
            "missing_node_constraint_property".to_owned(),
            "/nodes/person/constraints/bad_type/properties/0".to_owned()
        )]
    );
}

#[test]
fn validator_added_more_than_once_runs_once() {
    struct Repeated;
    impl ontology_graph_spec::Validation for Repeated {
        fn name(&self) -> &'static str {
            "RelationshipKeyOverlap"
        }
        fn validate(&self, _: &GraphModel, issues: &mut Vec<Issue>) {
            issues.push(Issue::new("repeated", "repeated", "/"));
        }
    }
    let set = ValidationSet::core()
        .with_validator(Repeated)
        .with_validator(Repeated);
    let issues = model("{}").validate(&set);
    assert_eq!(
        codes_and_paths(&issues),
        [("repeated".to_owned(), "/".to_owned())]
    );

    // A validator already in the set by name keeps its place and the later one is skipped.
    let issues = model("{}").validate(&ValidationSet::all().with_validator(Repeated));
    assert!(issues.is_empty(), "{issues:?}");
}

#[test]
fn all_covers_every_set() {
    // The union of every set flags issues from each of them on one model.
    let issues = model(
        "{\"nodes\":{\"person\":{
            \"properties\":{\"name\":{\"type\":\"STRING\"}},
            \"constraints\":{
                \"name_key\":{\"type\":\"KEY\",\"properties\":[\"name\"],\"name\":\"shared\"},
                \"name_unique\":{\"type\":\"UNIQUE\",\"properties\":[\"name\"],\"name\":\"shared\"}}}}}",
    )
    .validate(&ValidationSet::all());
    let codes: Vec<&str> = issues.iter().map(|issue| issue.code.as_str()).collect();
    // core
    assert!(
        codes.contains(&"duplicate_index_or_constraint_name"),
        "{codes:?}"
    );
    // labelled
    assert!(
        codes.contains(&"missing_node_identifier_label"),
        "{codes:?}"
    );
    // consistent_schema
    assert!(codes.contains(&"missing_property_name"), "{codes:?}");
    // well_constrained
    assert!(
        codes.contains(&"redundant_node_constraint_key_overlap"),
        "{codes:?}"
    );
    // Nothing else fires: the KEY and UNIQUE constraints cover the same single property, which
    // only the key overlap flags.
    assert_eq!(codes.len(), 5, "{codes:?}");
}

/// A model with node `a` (property `id`), relationship `r` from `a` to `a`, a local `nodes` and a
/// local `rels` table, and the given mappings in the list `load`.
fn mapping_model(mappings: &str) -> GraphModel {
    raw_model(&format!(
        r#"{{
          "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
          "version": "1",
          "id": "t",
          "nodes": {{ "a": {{ "properties": {{ "id": {{ "type": "STRING" }} }} }} }},
          "relationships": {{ "r": {{ "type": "R", "from": {{ "node": "a" }}, "to": {{ "node": "a" }} }} }},
          "extensions": {{
            "data_source_tables": {{
              "nodes": {{ "source": "local", "columns": [{{ "name": "id" }}] }},
              "rels": {{ "source": "local", "columns": [{{ "name": "from_id" }}, {{ "name": "to_id" }}] }}
            }},
            "data_source_mappings": {{ "load": [{mappings}] }}
          }}
        }}"#
    ))
}

const COLUMN_NODE_MAPPING: &str = r#"{ "type": "NODE", "node": "a", "table": "nodes", "properties": {}, "identifying_columns": ["id"] }"#;

/// Validates with `set`, leaving out the relationship endpoint issues: the mappings these tests
/// write are partial on purpose, and the endpoints have a spec-test case of their own.
fn run_validators(model: &GraphModel, set: &ValidationSet) -> Vec<Issue> {
    model
        .validate(set)
        .into_iter()
        .filter(|issue| {
            !matches!(
                issue.code.as_str(),
                "missing_relationship_source_mapping" | "missing_relationship_target_mapping"
            )
        })
        .collect()
}

#[test]
fn mapping_columns() {
    let mappable = ValidationSet::mappable();
    let ok = r#"{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels",
        "from_node_identifier": [{ "node_column": "id", "relationship_column": "from_id" }] }"#;
    assert_eq!(
        run_validators(
            &mapping_model(&format!("{COLUMN_NODE_MAPPING}, {ok}")),
            &mappable
        ),
        []
    );

    let bad = r#"{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels",
        "identifying_columns": ["x"],
        "from_node_identifier": [{ "node_column": "y", "relationship_column": "z" }] }"#;
    let issues = run_validators(
        &mapping_model(&format!("{COLUMN_NODE_MAPPING}, {bad}")),
        &mappable,
    );
    assert_eq!(
        codes_and_paths(&issues),
        [
            ("unknown_mapping_column", "/extensions/data_source_mappings/load/1/identifying_columns/0"),
            ("unknown_mapping_column", "/extensions/data_source_mappings/load/1/from_node_identifier/0/relationship_column"),
            ("unknown_mapping_column", "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column"),
        ]
        .map(|(code, path)| (code.to_owned(), path.to_owned()))
    );
    let details = |table: &str, column: &str| {
        [("table", table), ("column", column)]
            .map(|(k, v)| (k.to_owned(), v.to_owned()))
            .into_iter()
            .collect::<std::collections::BTreeMap<_, _>>()
    };
    assert_eq!(issues[0].details, details("rels", "x"));
    assert_eq!(issues[1].details, details("rels", "z"));
    assert_eq!(issues[2].details, details("nodes", "y"));

    // Tables which aren't declared are skipped.
    let undeclared = r#"{ "type": "NODE", "node": "a", "table": "other", "properties": {}, "identifying_columns": ["q"] }"#;
    assert_eq!(run_validators(&mapping_model(undeclared), &mappable), []);
}

#[test]
fn mapping_identification() {
    let mappable = ValidationSet::mappable();
    let relationship = |identifier: &str| {
        format!(
            r#"{{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels", "from_node_identifier": [{identifier}] }}"#
        )
    };
    let column = relationship(r#"{ "node_column": "id", "relationship_column": "from_id" }"#);
    assert_eq!(
        run_validators(
            &mapping_model(&format!("{COLUMN_NODE_MAPPING}, {column}")),
            &mappable
        ),
        []
    );

    let node = r#"{ "type": "NODE", "node": "a", "table": "nodes", "properties": { "id": { "column": "id" } },
        "identifying_properties": ["id"], "identifying_columns": ["id"] }"#;
    let issues = run_validators(&mapping_model(&format!("{node}, {column}")), &mappable);
    assert_eq!(
        codes_and_paths(&issues),
        [
            (
                "mixed_mapping_identification",
                "/extensions/data_source_mappings/load/0/identifying_columns"
            ),
            (
                "mixed_mapping_identification",
                "/extensions/data_source_mappings/load/1/from_node_identifier/0/node_column"
            ),
        ]
        .map(|(code, path)| (code.to_owned(), path.to_owned()))
    );
    let details: std::collections::BTreeMap<String, String> =
        [("style".to_owned(), "properties".to_owned())].into();
    assert_eq!(issues[0].details, details);
    assert_eq!(
        issues[0].message,
        "Mappings are identified by properties, so this one can't be identified by columns"
    );
}

#[test]
fn mapping_deprecated_fields() {
    let mappable = ValidationSet::mappable();
    let node = r#"{ "type": "NODE", "node": "a", "table": "nodes", "properties": {}, "identifying_properties": ["id"] }"#;
    let empty = r#"{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels", "key": [] }"#;
    assert_eq!(
        run_validators(&mapping_model(&format!("{node}, {empty}")), &mappable),
        []
    );

    let node =
        r#"{ "type": "NODE", "node": "a", "table": "nodes", "properties": {}, "key": ["id"] }"#;
    let relationship = r#"{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels", "key": ["w"],
        "from_node": { "label": "A", "properties": { "id": { "column": "f" } } },
        "to_node": { "properties": { "id": { "column": "t" } } } }"#;
    let issues = run_validators(
        &mapping_model(&format!("{node}, {relationship}")),
        &mappable,
    );
    let deprecated: Vec<_> = issues
        .iter()
        .filter(|issue| issue.code == "deprecated_mapping_field")
        .cloned()
        .collect();
    assert_eq!(
        codes_and_paths(&deprecated),
        [
            "/extensions/data_source_mappings/load/0/key",
            "/extensions/data_source_mappings/load/1/key",
            "/extensions/data_source_mappings/load/1/from_node",
            "/extensions/data_source_mappings/load/1/to_node",
        ]
        .map(|path| ("deprecated_mapping_field".to_owned(), path.to_owned()))
    );
    let details: std::collections::BTreeMap<String, String> = [
        ("field".to_owned(), "from_node".to_owned()),
        ("replacement".to_owned(), "from_node_identifier".to_owned()),
    ]
    .into();
    assert_eq!(deprecated[2].details, details);
}

#[test]
fn mapping_identifying_consistency() {
    let mappable = ValidationSet::mappable();
    let node = |table: &str, identifying: &str| {
        format!(
            r#"{{ "type": "NODE", "node": "a", "table": "{table}", "properties": {{}}, {identifying} }}"#
        )
    };
    let same = format!(
        "{}, {}",
        node("nodes", r#""identifying_columns": ["id", "x"]"#),
        node("nodes", r#""identifying_columns": ["x", "id"]"#)
    );
    let consistent: Vec<_> = run_validators(&mapping_model(&same), &mappable)
        .into_iter()
        .filter(|issue| issue.code.starts_with("inconsistent_"))
        .collect();
    assert_eq!(consistent, []);

    let differing = format!(
        "{}, {}, {}",
        node("nodes", r#""identifying_columns": ["id"]"#),
        node("nodes", r#""identifying_columns": ["x"]"#),
        node("nodes", r#""identifying_properties": ["id"]"#),
    );
    let relationships = r#"{ "type": "RELATIONSHIP", "relationship": "r", "table": "rels", "identifying_properties": ["w"] },
        { "type": "RELATIONSHIP", "relationship": "r", "table": "rels" }"#;
    let issues: Vec<_> = run_validators(
        &mapping_model(&format!("{differing}, {relationships}")),
        &mappable,
    )
    .into_iter()
    .filter(|issue| issue.code.starts_with("inconsistent_"))
    .collect();
    assert_eq!(
        codes_and_paths(&issues),
        [
            (
                "inconsistent_node_mapping_key",
                "/extensions/data_source_mappings/load/1/identifying_columns"
            ),
            (
                "inconsistent_node_mapping_key",
                "/extensions/data_source_mappings/load/2/identifying_properties"
            ),
            (
                "inconsistent_node_mapping_key",
                "/extensions/data_source_mappings/load/2/identifying_columns"
            ),
            (
                "inconsistent_relationship_mapping_key",
                "/extensions/data_source_mappings/load/4/identifying_properties"
            ),
        ]
        .map(|(code, path)| (code.to_owned(), path.to_owned()))
    );
    let details: std::collections::BTreeMap<String, String> =
        [("node".to_owned(), "a".to_owned())].into();
    assert_eq!(issues[0].details, details);
}

#[test]
fn mapping_node_identifier() {
    let core = ValidationSet::core();
    let relationship = |from: &str| {
        mapping_model(&format!(
            r#"{{ "type": "RELATIONSHIP", "relationship": "r", "table": "t",
                 "from_node_identifier": [{from}],
                 "to_node_identifier": [{{ "node_property": "id", "relationship_column": "to_id" }}] }}"#
        ))
    };
    assert_eq!(
        run_validators(
            &relationship(r#"{ "node_column": "id", "relationship_column": "from_id" }"#),
            &core
        ),
        []
    );

    for identifier in [
        r#"{ "node_property": "id", "node_column": "id", "relationship_column": "from_id" }"#,
        r#"{ "relationship_column": "from_id" }"#,
    ] {
        let issues = run_validators(&relationship(identifier), &core);
        assert_eq!(
            codes_and_paths(&issues),
            [(
                "invalid_mapping_node_identifier".to_owned(),
                "/extensions/data_source_mappings/load/0/from_node_identifier/0".to_owned()
            )]
        );
        assert_eq!(
            issues[0].details.get("relationship").map(String::as_str),
            Some("r")
        );
    }

    let issues = run_validators(
        &relationship(r#"{ "node_property": "nope", "relationship_column": "from_id" }"#),
        &core,
    );
    assert_eq!(
        codes_and_paths(&issues),
        [(
            "unknown_mapping_node_identifier_property".to_owned(),
            "/extensions/data_source_mappings/load/0/from_node_identifier/0/node_property"
                .to_owned()
        )]
    );
    assert_eq!(issues[0].details.get("node").map(String::as_str), Some("a"));
    assert_eq!(
        issues[0].details.get("property").map(String::as_str),
        Some("nope")
    );
}

#[test]
fn node_mapping_key_column_type() {
    let model = raw_model(
        r#"{
          "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
          "version": "1", "id": "t",
          "nodes": { "a": {} },
          "extensions": {
            "data_source_tables": { "nodes": { "source": "local", "columns": [
              { "name": "ok", "supported": ["STRING"] },
              { "name": "any" },
              { "name": "bad", "supported": ["BOOLEAN"] }
            ] } },
            "data_source_mappings": { "load": [
              { "type": "NODE", "node": "a", "table": "nodes", "properties": {},
                "identifying_columns": ["ok", "any", "bad", "missing"] }
            ] }
          }
        }"#,
    );
    assert_eq!(
        codes_and_paths(&model.validate(&ValidationSet::bulk_importable())),
        [(
            "invalid_node_mapping_key_type".to_owned(),
            "/extensions/data_source_mappings/load/0/identifying_columns/2".to_owned()
        )]
    );
}
