// Tests for converting mappings between identifying by properties and by columns.

use ontology_graph_spec::model::mapping::{IdentifierMapping, Mapping};
use ontology_graph_spec::{GraphModel, GraphSpec, MappingIdentification};

fn model(mappings: &str) -> GraphModel {
    GraphSpec::decode(&format!(
        r#"{{
          "schema": "https://neo4j.com/docs/ontology-graph-spec/1.3.0/schema.json",
          "version": "1",
          "id": "t",
          "nodes": {{ "a": {{ "properties": {{ "id": {{ "type": "STRING" }}, "name": {{ "type": "STRING" }} }} }} }},
          "relationships": {{ "r": {{ "type": "R", "from": {{ "node": "a" }}, "to": {{ "node": "a" }} }} }},
          "extensions": {{ "data_source_mappings": {{ "load": [{mappings}] }} }}
        }}"#
    ))
    .unwrap()
}

const NODE: &str = r#"{ "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id_col" } },
    "identifying_properties": ["id"] }"#;

fn relationship(identifier: &str) -> String {
    format!(
        r#"{{ "type": "RELATIONSHIP", "relationship": "r", "table": "rt", "from_node_identifier": [{identifier}] }}"#
    )
}

#[test]
fn convert_to_columns_and_back_without_changing_the_input() {
    let input = model(&format!(
        "{NODE}, {}",
        relationship(r#"{ "node_property": "id", "relationship_column": "f" }"#)
    ));
    let before = GraphSpec::Json.encode(&input).unwrap();
    let columns = input
        .convert_mapping_identification(MappingIdentification::Columns)
        .unwrap();
    assert_eq!(before, GraphSpec::Json.encode(&input).unwrap());
    let mappings = &columns.extensions.data_source_mappings["load"];
    let Mapping::Node(node) = &mappings[0] else {
        panic!("expected a node mapping")
    };
    assert_eq!(vec!["id_col".to_owned()], node.identifying_columns);
    assert!(node.identifying_properties.is_empty());
    let Mapping::Relationship(relationship) = &mappings[1] else {
        panic!("expected a relationship mapping")
    };
    assert_eq!(
        vec![IdentifierMapping {
            node_property: None,
            node_column: Some("id_col".to_owned()),
            relationship_column: "f".to_owned(),
        }],
        relationship.from_node_identifier
    );
    let properties = columns
        .convert_mapping_identification(MappingIdentification::Properties)
        .unwrap();
    assert_eq!(before, GraphSpec::Json.encode(&properties).unwrap());
}

#[test]
fn fail_when_an_identifying_property_has_no_column() {
    let input = model(
        r#"{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_properties": ["id"] }"#,
    );
    let error = input
        .convert_mapping_identification(MappingIdentification::Columns)
        .unwrap_err();
    assert_eq!(
        "Property 'id' of mapping 0 of 'load' isn't mapped to a column",
        error.to_string()
    );
}

#[test]
fn fail_when_an_identifying_column_isnt_mapped_to_a_property() {
    let input = model(
        r#"{ "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["x"] }"#,
    );
    let error = input
        .convert_mapping_identification(MappingIdentification::Properties)
        .unwrap_err();
    assert_eq!(
        "Column 'x' of mapping 0 of 'load' isn't mapped to a property",
        error.to_string()
    );
}

#[test]
fn fail_when_the_end_node_has_no_single_node_mapping() {
    let identifier = relationship(r#"{ "node_property": "id", "relationship_column": "f" }"#);
    let none = model(&identifier);
    assert!(none
        .convert_mapping_identification(MappingIdentification::Columns)
        .is_err());
    let two = model(&format!("{NODE}, {NODE}, {identifier}"));
    let error = two
        .convert_mapping_identification(MappingIdentification::Columns)
        .unwrap_err();
    assert_eq!(
        "The end node 'a' of mapping 2 of 'load' has 2 node mappings in the same set, expected exactly one",
        error.to_string()
    );
}

#[test]
fn fail_when_a_node_identifier_column_isnt_mapped_to_a_property_of_the_end_node() {
    let input = model(&format!(
        "{NODE}, {}",
        relationship(r#"{ "node_column": "other", "relationship_column": "f" }"#)
    ));
    assert!(input
        .convert_mapping_identification(MappingIdentification::Properties)
        .is_err());
}
