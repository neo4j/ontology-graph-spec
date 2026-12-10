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
package org.neo4j.spec.graph.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.Type;
import org.neo4j.spec.graph.model.Version;
import org.neo4j.spec.graph.model.type.ToolParameterType;
import org.neo4j.spec.graph.model.type.ToolType;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validations;

class ToolsTest {
    private static String document(String rootTools, String nodeTools, String relationshipTools) {
        return """
                {
                  "schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
                  "version": "1",
                  "id": "test",
                  "nodes": { "a": { "labels": { "identifier": "A" }, "extensions": { "tools": %s } } },
                  "relationships": { "r": { "type": "R", "from": { "node": "a" }, "to": { "node": "a" },
                    "extensions": { "tools": %s } } },
                  "extensions": { "tools": %s }
                }
                """.formatted(nodeTools, relationshipTools, rootTools);
    }

    private static String tool(String parameters) {
        return """
                { "type": "CANONICAL_READ_QUERY", "name": "N", "description": "D", "query": "RETURN 1"%s }
                """.formatted(parameters);
    }

    private static GraphModel decode(String json) {
        return GraphSpec.json().decodeFromString(json);
    }

    private static List<Issue> validate(String json) {
        return decode(json).validate(Validations.core());
    }

    @Test
    void decodesToolsOnAllThreeOwners() {
        var json = document(
                "{ \"root\": "
                        + tool(", \"parameters\": { \"p\": { \"type\": \"LIST<STRING>\", \"description\": \"x\" } }")
                        + " }",
                "{ \"n\": " + tool("") + " }",
                "{ \"rel\": " + tool("") + " }");
        var model = decode(json);
        var root = model.getExtensions().getTools().get("root");
        assertEquals(ToolType.CANONICAL_READ_QUERY, root.getType());
        assertEquals("RETURN 1", root.getQuery());
        assertEquals(
                ToolParameterType.LIST_STRING, root.getParameters().get("p").getType());
        assertEquals("x", root.getParameters().get("p").getDescription());
        assertTrue(model.getNodes().get("a").getExtensions().getTools().containsKey("n"));
        assertTrue(model.getRelationships().get("r").getExtensions().getTools().containsKey("rel"));
        assertEquals(model, decode(GraphSpec.json().encodeToString(model)));
    }

    @Test
    void encodeKeepsFieldOrderAndOmitsEmptyDefaults() {
        var json = document(
                "{ \"t\": " + tool(", \"parameters\": { \"p\": { \"type\": \"STRING\" } }") + " }", "{}", "{}");
        var encoded = GraphSpec.json().encodeToString(decode(json));
        assertTrue(encoded.indexOf("\"type\"") >= 0);
        assertTrue(encoded.indexOf("\"query\"") < encoded.indexOf("\"parameters\""));
        assertTrue(encoded.indexOf("\"data_source_tables\"") < 0);
        var noParams = GraphSpec.json().encodeToString(decode(document("{ \"t\": " + tool("") + " }", "{}", "{}")));
        assertFalse(noParams.contains("parameters"));
        assertFalse(encoded.contains("\"description\": \"\""));
    }

    @Test
    void missingRequiredFieldsAreRejected() {
        for (String field : List.of("type", "name", "description", "query")) {
            var tool = tool("").replaceAll("\"" + field + "\": \"[A-Z_a-z0-9 ]*\",?", "");
            assertThrows(
                    IllegalArgumentException.class,
                    () -> decode(document("{ \"t\": " + tool + " }", "{}", "{}")),
                    field);
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> decode(document("{ \"t\": " + tool(", \"parameters\": { \"p\": {} }") + " }", "{}", "{}")));
    }

    @Test
    void unknownToolTypeIsRejected() {
        var tool = tool("").replace("CANONICAL_READ_QUERY", "NOPE");
        assertThrows(IllegalArgumentException.class, () -> decode(document("{ \"t\": " + tool + " }", "{}", "{}")));
    }

    @Test
    void unknownKeysAreIgnored() {
        var tool = tool(", \"extra\": 1");
        assertEquals(
                1,
                decode(document("{ \"t\": " + tool + " }", "{}", "{}"))
                        .getExtensions()
                        .getTools()
                        .size());
    }

    @Test
    void invalidToolIdsAreReported() {
        var issues = validate(document("{ \"a b\": " + tool("") + " }", "{ \"c.d\": " + tool("") + " }", "{}"));
        assertEquals(
                List.of("invalid_tool_id", "invalid_tool_id"),
                issues.stream().map(Issue::getCode).toList());
        var paths = issues.stream().map(Issue::getPath).toList();
        assertTrue(paths.contains("/extensions/tools/a b"));
        assertTrue(paths.contains("/nodes/a/extensions/tools/c.d"));
    }

    @Test
    void everySupportedParameterTypeDecodes() {
        for (ToolParameterType type : ToolParameterType.values()) {
            var json = document(
                    "{ \"t\": " + tool(", \"parameters\": { \"p\": { \"type\": \"" + type.value() + "\" } }") + " }",
                    "{}",
                    "{}");
            var model = decode(json);
            assertEquals(
                    type,
                    model.getExtensions()
                            .getTools()
                            .get("t")
                            .getParameters()
                            .get("p")
                            .getType());
            assertEquals(model, decode(GraphSpec.json().encodeToString(model)));
        }
    }

    @Test
    void parameterTypesOutsideTheSupportedSubsetAreRejected() {
        for (String type :
                List.of("POINT", "LIST<POINT>", "DATE", "ANY", "LIST<ANY>", "VECTOR<FLOAT>", "FLOAT32", "INTEGER64")) {
            var json = document(
                    "{ \"t\": " + tool(", \"parameters\": { \"p\": { \"type\": \"" + type + "\" } }") + " }",
                    "{}",
                    "{}");
            var error = assertThrows(IllegalArgumentException.class, () -> decode(json), type);
            assertTrue(error.getMessage().contains("Unknown ToolParameterType '" + type + "'"), error.getMessage());
        }
    }

    @Test
    void validToolsProduceNoIssues() {
        var json = document(
                "{ \"a-b_9\": " + tool(", \"parameters\": { \"p\": { \"type\": \"LIST<FLOAT>\" } }") + " }",
                "{}",
                "{}");
        assertTrue(validate(json).isEmpty());
    }

    @Test
    void toolNameAndDescriptionLengthsAreChecked() {
        var tool = "{ \"type\": \"CANONICAL_READ_QUERY\", \"name\": \"" + "n".repeat(257) + "\", \"description\": \""
                + "d".repeat(1025) + "\", \"query\": \"RETURN 1\" }";
        var issues = validate(document("{ \"t\": " + tool + " }", "{}", "{}"));
        var codes = issues.stream().map(Issue::getCode).sorted().toList();
        assertEquals(List.of("description_too_long", "name_too_long"), codes);
        assertTrue(issues.stream().anyMatch(issue -> "/extensions/tools/t/name".equals(issue.getPath())));
    }

    @Test
    void migrationToV12RejectsTools() {
        for (var json : List.of(
                document("{ \"t\": " + tool("") + " }", "{}", "{}"),
                document("{}", "{ \"t\": " + tool("") + " }", "{}"),
                document("{}", "{}", "{ \"t\": " + tool("") + " }"))) {
            var error = assertThrows(IllegalArgumentException.class, () -> GraphSpec.json()
                    .encodeToString(decode(json), Type.GRAPH_SPEC, Version.V1_2));
            assertTrue(error.getMessage().contains("can't be expressed in 1.2.0"), error.getMessage());
        }
    }

    @Test
    void migrationToV12AllowsEmptyTools() {
        var json = document("{}", "{}", "{}");
        assertTrue(GraphSpec.json()
                .encodeToString(decode(json), Type.GRAPH_SPEC, Version.V1_2)
                .contains("1.2.0"));
    }
}
