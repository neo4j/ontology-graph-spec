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
package org.neo4j.spec.graph.migrate.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.migrate.MigrationPath;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;
import org.neo4j.spec.graph.model.extension.source.TableColumn;
import org.neo4j.spec.graph.model.property.Neo4jType;

class GraphSpecV2_0GraphSpecV3_0Test {
    private static String document(
            List<String> propertyTypes, String suggested, List<String> supported, String version) {
        List<String> properties = new ArrayList<>();
        for (int i = 0; i < propertyTypes.size(); i++) {
            properties.add("\"p" + i + "\": { \"type\": \"" + propertyTypes.get(i) + "\" }");
        }
        String supports = supported.stream().map(s -> "\"" + s + "\"").collect(Collectors.joining(","));
        String relationshipType = version.equals("2.0.0") ? "LIST<FLOAT32>" : "LIST<FLOAT>";
        return """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/%s/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": { %s } } },
                  "relationships": {
                    "r": {
                      "type": "R", "from": { "node": "a" }, "to": { "node": "a" },
                      "properties": { "q": { "type": "%s" } }
                    }
                  },
                  "extensions": {
                    "data_source_tables": {
                      "t": {
                        "source": "s",
                        "columns": [ { "name": "c", "suggested": "%s", "supported": [ %s ] } ]
                      }
                    }
                  }
                }
                """.formatted(version, String.join(",", properties), relationshipType, suggested, supports);
    }

    private static String document(List<String> propertyTypes) {
        return document(propertyTypes, "STRING", List.of(), "2.0.0");
    }

    private static GraphModel decode(String json) {
        return GraphSpec.json().decodeFromString(json);
    }

    private static List<Neo4jType> types(String json) {
        return decode(json).getNodes().get("a").getProperties().values().stream()
                .map(p -> p.getType())
                .collect(Collectors.toList());
    }

    private static TableColumn column(String json) {
        return decode(json)
                .getExtensions()
                .getDataSourceTables()
                .get("t")
                .getColumns()
                .get(0);
    }

    @Test
    void propertyTypesAreMapped() {
        var input = List.of(
                "FLOAT32",
                "LIST<FLOAT32>",
                "INTEGER8",
                "INTEGER16",
                "INTEGER32",
                "LIST<INTEGER8>",
                "LIST<INTEGER16>",
                "LIST<INTEGER32>",
                "LIST<ANY>");
        var expected = List.of(
                Neo4jType.FLOAT,
                Neo4jType.LIST_FLOAT,
                Neo4jType.INTEGER,
                Neo4jType.INTEGER,
                Neo4jType.INTEGER,
                Neo4jType.LIST_INTEGER,
                Neo4jType.LIST_INTEGER,
                Neo4jType.LIST_INTEGER,
                Neo4jType.ANY);
        assertEquals(expected, types(document(input)));
    }

    @Test
    void relationshipPropertyTypesAreMapped() {
        var model = decode(document(List.of()));
        assertEquals(
                Neo4jType.LIST_FLOAT,
                model.getRelationships().get("r").getProperties().get("q").getType());
    }

    @Test
    void vectorTypesAreUnchanged() {
        var input = List.of("VECTOR<FLOAT32>", "VECTOR<INTEGER8>", "VECTOR<FLOAT>");
        assertEquals(
                List.of(Neo4jType.VECTOR_FLOAT32, Neo4jType.VECTOR_INTEGER8, Neo4jType.VECTOR_FLOAT),
                types(document(input)));
    }

    @Test
    void suggestedTypeIsMapped() {
        assertEquals(
                Neo4jType.INTEGER,
                column(document(List.of(), "INTEGER16", List.of(), "2.0.0")).getSuggested());
        assertEquals(
                Neo4jType.ANY,
                column(document(List.of(), "LIST<ANY>", List.of(), "2.0.0")).getSuggested());
    }

    @Test
    void supportedTypesAreMappedAndDeduplicatedKeepingTheFirst() {
        var json = document(
                List.of(),
                "STRING",
                List.of("FLOAT32", "FLOAT", "STRING", "INTEGER8", "INTEGER32", "LIST<ANY>", "ANY"),
                "2.0.0");
        assertEquals(
                List.of(Neo4jType.FLOAT, Neo4jType.STRING, Neo4jType.INTEGER, Neo4jType.ANY),
                column(json).getSupported());
    }

    @Test
    void aListOfAnyEncodesTheSameAsAny() {
        var migrated = GraphSpec.json().encodeToString(decode(document(List.of("LIST<ANY>"))));
        var nativeJson =
                GraphSpec.json().encodeToString(decode(document(List.of("ANY"), "STRING", List.of(), "3.0.0")));
        assertEquals(nativeJson, migrated);
        assertFalse(migrated.contains("LIST<ANY>"));
    }

    @Test
    void outputIsStampedWithTheLatestVersion() {
        var encoded = GraphSpec.json().encodeToString(decode(document(List.of("FLOAT32"))));
        assertTrue(encoded.contains("/3.1.0/schema.json"));
        assertFalse(encoded.contains("\"FLOAT32\""));
    }

    @Test
    void aDocumentWithoutRemovedTypesIsUnchanged() {
        var json = document(
                        List.of("STRING", "LIST<STRING>", "VECTOR<FLOAT32>"),
                        "STRING",
                        List.of("STRING", "FLOAT"),
                        "2.0.0")
                .replace("LIST<FLOAT32>", "STRING");
        assertEquals(decode(json.replace("/2.0.0/", "/3.1.0/")), decode(json));
        assertEquals(List.of(Neo4jType.STRING, Neo4jType.FLOAT), column(json).getSupported());
    }

    @Test
    void migratesFrom120() {
        var json = """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/1.2.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "properties": { "x": { "name": "x", "type": "INTEGER8" } } } }
                }
                """;
        var model = decode(json);
        assertEquals(Version.LATEST, Version.parseSchemaVersion(model.getSchema()));
        assertEquals(
                Neo4jType.INTEGER,
                model.getNodes().get("a").getProperties().get("x").getType());
    }

    @Test
    void latestIs310AndIncludesEveryEarlierRelease() {
        assertEquals("3.1.0", Version.LATEST);
        assertEquals(List.of("1.0.0", "1.1.0", "1.2.0", "2.0.0", "3.0.0", "3.1.0"), Version.graphSpecVersions());
    }

    @Test
    void latestSpecMigratesToEveryReleasedVersion() {
        var path = new MigrationPath(GraphSpec.json().getConfiguration().getMigrations());
        for (String version : Version.graphSpecVersions()) {
            assertNotNull(
                    path.findPath(Type.GRAPH_SPEC + ":" + Version.LATEST, Type.GRAPH_SPEC + ":" + version),
                    "No migration from graph spec " + Version.LATEST + " to " + version);
        }
    }
}
