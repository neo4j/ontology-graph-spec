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
package org.neo4j.spec.graph.model.extension.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.GraphModel;

class MappingConversionTest {
    private static GraphModel model(String mappings) {
        return GraphSpec.json().decodeFromString("""
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
                  "version": "1",
                  "id": "t",
                  "nodes": { "a": { "properties": { "id": { "type": "STRING" }, "name": { "type": "STRING" } } } },
                  "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" } } },
                  "extensions": { "data_source_mappings": { "load": [%s] } }
                }
                """.formatted(mappings));
    }

    private static final String NODE = """
            { "type": "NODE", "node": "a", "table": "t", "properties": { "id": { "column": "id_col" } },
              "identifying_properties": ["id"] }""";

    private static String relationship(String identifier) {
        return """
                { "type": "RELATIONSHIP", "relationship": "r", "table": "rt", "from_node_identifier": [%s] }""".formatted(identifier);
    }

    @Test
    void convertToColumnsAndBackWithoutChangingTheInput() {
        GraphModel input =
                model(NODE + ", " + relationship("{ \"node_property\": \"id\", \"relationship_column\": \"f\" }"));
        String before = GraphSpec.json().encodeToString(input);
        GraphModel columns = GraphModel.convertMappingIdentification(input, MappingIdentification.COLUMNS);
        assertEquals(before, GraphSpec.json().encodeToString(input));
        List<Mapping> mappings = columns.getExtensions().getDataSourceMappings().get("load");
        NodeMapping node = (NodeMapping) mappings.get(0);
        assertEquals(List.of("id_col"), node.getIdentifyingColumns());
        assertTrue(node.getIdentifyingProperties().isEmpty());
        IdentifierMapping identifier =
                ((RelationshipMapping) mappings.get(1)).getFromNodeIdentifier().get(0);
        assertEquals(IdentifierMapping.builder("f").nodeColumn("id_col").build(), identifier);
        GraphModel properties = columns.convertMappingIdentification(MappingIdentification.PROPERTIES);
        assertEquals(before, GraphSpec.json().encodeToString(properties));
    }

    @Test
    void failWhenAnIdentifyingPropertyHasNoColumn() {
        GraphModel input = model("""
                { "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_properties": ["id"] }""");
        MappingConversionException error = assertThrows(
                MappingConversionException.class,
                () -> input.convertMappingIdentification(MappingIdentification.COLUMNS));
        assertEquals("Property 'id' of mapping 0 of 'load' isn't mapped to a column", error.getMessage());
    }

    @Test
    void failWhenAnIdentifyingColumnIsntMappedToAProperty() {
        GraphModel input = model("""
                { "type": "NODE", "node": "a", "table": "t", "properties": {}, "identifying_columns": ["x"] }""");
        MappingConversionException error = assertThrows(
                MappingConversionException.class,
                () -> input.convertMappingIdentification(MappingIdentification.PROPERTIES));
        assertEquals("Column 'x' of mapping 0 of 'load' isn't mapped to a property", error.getMessage());
    }

    @Test
    void failWhenTheEndNodeHasNoSingleNodeMapping() {
        String identifier = relationship("{ \"node_property\": \"id\", \"relationship_column\": \"f\" }");
        GraphModel none = model(identifier);
        MappingConversionException error = assertThrows(
                MappingConversionException.class,
                () -> none.convertMappingIdentification(MappingIdentification.COLUMNS));
        assertEquals(
                "The end node 'a' of mapping 0 of 'load' has 0 node mappings in the same set, expected exactly one",
                error.getMessage());
        GraphModel two = model(NODE + ", " + NODE + ", " + identifier);
        assertThrows(
                MappingConversionException.class,
                () -> two.convertMappingIdentification(MappingIdentification.COLUMNS));
    }

    @Test
    void failWhenANodeIdentifierColumnIsntMappedToAPropertyOfTheEndNode() {
        GraphModel input =
                model(NODE + ", " + relationship("{ \"node_column\": \"other\", \"relationship_column\": \"f\" }"));
        assertThrows(
                MappingConversionException.class,
                () -> input.convertMappingIdentification(MappingIdentification.PROPERTIES));
    }
}
