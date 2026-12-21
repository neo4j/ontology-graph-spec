package org.neo4j.spec.graph.spectests;

import static java.util.Comparator.comparing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.neo4j.spec.graph.GraphSpec;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Runs the Java API against the spec tests. The cases directory is passed as the {@code specTests.cases} system
 * property.
 */
class SpecTests {

    private static final Path CASES = Path.of(System.getProperty("specTests.cases"));
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Map<String, List<Validation>> SETS = Api.validationSets();

    @TestFactory
    Stream<DynamicTest> documents() {
        return caseDirs("documents").map(dir -> dynamicTest(dir.getFileName().toString(), () -> {
            Path json = dir.resolve("model.json");
            Path yaml = dir.resolve("model.yaml");
            for (Path file : olderVersionFiles(dir)) {
                String name = file.getFileName().toString();
                String version = name.substring("as-".length(), name.lastIndexOf('.'));
                GraphSpec spec = name.endsWith(".yaml") ? Api.yaml() : Api.json();
                String encoded = spec.encodeToString(decode(json), "graph_spec", version);
                if (name.endsWith(".yaml")) {
                    assertEquals(read(file), encoded, "model.json encoded as " + version + " YAML");
                } else {
                    assertEquals(
                        JSON.readTree(read(file)), JSON.readTree(encoded), "model.json encoded as " + version + " JSON");
                }
            }
            for (Path file : documentFiles(dir)) {
                GraphModel model = decode(file);
                assertEquals(
                    JSON.readTree(read(json)),
                    JSON.readTree(Api.json().encodeToString(model)),
                    file.getFileName() + " encoded as JSON");
                assertEquals(read(yaml), Api.yaml().encodeToString(model), file.getFileName() + " encoded as YAML");
            }
            assertEquals(List.of(), decode(json).validate(Api.validationSets().get("core")), "core issues");
        }));
    }

    @TestFactory
    Stream<DynamicTest> validate() {
        return caseDirs("validate")
            .flatMap(set -> caseDirs("validate/" + set.getFileName()))
            .map(dir -> {
                String set = dir.getParent().getFileName().toString();
                String name = set + "/" + dir.getFileName();
                return dynamicTest(name, () -> {
                    JsonNode expectedIssues = JSON.readTree(read(dir.resolve("issues.json")));
                    List<JsonNode> expected = StreamSupport.stream(expectedIssues.spliterator(), false)
                        .sorted(comparing(JsonNode::toString))
                        .toList();

                    for (Path input : List.of(dir.resolve("input.json"), dir.resolve("input.yaml"))) {
                        List<Issue> issues = decode(input).validate(SETS.get(set));
                        for (Issue issue : issues) {
                            assertFalse(issue.getMessage().isBlank(), "issue " + issue.getCode() + " has a message");
                            assertNotNull(issue.getPath(), "issue " + issue.getCode() + " has a path");
                        }

                        List<JsonNode> actual = issues.stream().map(SpecTests::validationIssue).sorted(comparing(JsonNode::toString)).toList();
                        assertEquals(expected, actual, "issues for " + input.getFileName() + " with set " + set);
                    }
                });
            });
    }

    /** Converting the mappings of {@code properties.json} to columns gives {@code columns.json}, and back again. */
    @TestFactory
    Stream<DynamicTest> convert() {
        return caseDirs("convert").map(dir -> dynamicTest(dir.getFileName().toString(), () -> {
            Path properties = dir.resolve("properties.json");
            Path columns = dir.resolve("columns.json");
            GraphModel toColumns = Api.convert(decode(properties), "columns");
            assertEquals(
                JSON.readTree(read(columns)),
                JSON.readTree(Api.json().encodeToString(toColumns)),
                "properties to columns");
            GraphModel toProperties = Api.convert(decode(columns), "properties");
            assertEquals(
                JSON.readTree(read(properties)),
                JSON.readTree(Api.json().encodeToString(toProperties)),
                "columns to properties");
        }));
    }

    private static Stream<Path> caseDirs(String path) {
        try (Stream<Path> entries = Files.list(CASES.resolve(path))) {
            return entries.filter(Files::isDirectory).sorted().toList().stream();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The canonical {@code model.json} and {@code model.yaml} first, then every alternative form of the same model. */
    private static List<Path> documentFiles(Path dir) throws IOException {
        List<Path> files = new ArrayList<>(List.of(dir.resolve("model.json"), dir.resolve("model.yaml")));
        try (Stream<Path> entries = Files.list(dir)) {
            entries.filter(f -> f.toString().matches(".*\\.(json|yaml)$")
                            && !f.getFileName().toString().startsWith("model.")
                            && !f.getFileName().toString().startsWith("as-"))
                .sorted()
                .forEach(files::add);
        }
        return files;
    }

    /** The {@code as-<version>} files, which {@code model.json} is encoded as when targeting that older spec version. */
    private static List<Path> olderVersionFiles(Path dir) throws IOException {
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.filter(f -> f.getFileName().toString().matches("as-.+\\.(json|yaml)"))
                .sorted()
                .toList();
        }
    }

    private static GraphModel decode(Path file) throws IOException {
        GraphSpec spec = file.toString().endsWith(".yaml") ? Api.yaml() : Api.json();
        return spec.decodeFromString(read(file));
    }

    private static JsonNode validationIssue(Issue issue) {
        ObjectNode node = JSON.createObjectNode().put("code", issue.getCode()).put("path", issue.getPath());
        node.set("details", JSON.valueToTree(issue.getDetails()));
        return node;
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file);
    }
}
