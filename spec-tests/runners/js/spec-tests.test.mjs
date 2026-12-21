// Runs the npm package against the spec tests under spec-tests/cases.
//
// The package under test is whatever `@neo4j/ontology-graph-spec` resolves to: the local build by default, or a
// published version after `npm install @neo4j/ontology-graph-spec@<version> --no-save`.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { basename, join } from "node:path";
import { GraphModel, GraphSpec, MappingIdentification, Validations } from "@neo4j/ontology-graph-spec";

const cases = join(import.meta.dirname, "../../cases");

const sets = {
  core: Validations.core,
  labelled: Validations.labelled,
  consistent_schema: Validations.consistentSchema,
  mappable: Validations.mappable,
  bulk_importable: Validations.bulkImportable,
  well_constrained: Validations.wellConstrained,
  all: Validations.all,
};

const caseDirs = (path) =>
  readdirSync(join(cases, path), { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map((entry) => join(cases, path, entry.name))
    .sort();

const read = (file) => readFileSync(file, "utf8");
const documentFiles = (dir) => [
  join(dir, "model.json"),
  join(dir, "model.yaml"),
  ...readdirSync(dir).filter((name) => /\.(json|yaml)$/.test(name) && !name.startsWith("model.") && !name.startsWith("as-")).sort().map((name) => join(dir, name)),
];
// JavaScript has a single number type, so it writes a whole float as `100` where the other libraries write `100.0`
const withoutWholeFloatZero = (yaml) => yaml.replace(/(?<=(?:: |^\s*- |\[|\[[\d., -]*, ))(-?\d+)\.0(?=$|,|\]| \})/gm, "$1");
const olderVersionFiles = (dir) =>
  readdirSync(dir).filter((name) => /^as-.+\.(json|yaml)$/.test(name)).sort().map((name) => join(dir, name));
const decode = (file) => (file.endsWith(".yaml") ? GraphSpec.Yaml : GraphSpec.Json).decodeFromString(read(file));
const validate = (model, set) => GraphModel.validate(model, sets[set]).asJsReadonlyArrayView();

const validationIssue = (issue) => ({
  code: issue.code,
  path: issue.path ?? null,
  details: Object.fromEntries(issue.details.asJsReadonlyMapView()),
});
const sorted = (issues) => [...issues].sort((a, b) => JSON.stringify(a).localeCompare(JSON.stringify(b)));

for (const dir of caseDirs("documents")) {
  test(`documents/${basename(dir)}`, () => {
    const json = join(dir, "model.json");
    const yaml = join(dir, "model.yaml");
    for (const file of olderVersionFiles(dir)) {
      // `as-<version>.json|yaml` is what model.json is encoded as when targeting that older spec version
      const version = basename(file).replace(/^as-/, "").replace(/\.(json|yaml)$/, "");
      const spec = file.endsWith(".yaml") ? GraphSpec.Yaml : GraphSpec.Json;
      const encoded = spec.encodeToString(decode(json), "graph_spec", version);
      if (file.endsWith(".yaml")) {
        assert.equal(encoded, withoutWholeFloatZero(read(file)), `model.json encoded as ${version} YAML`);
      } else {
        assert.deepEqual(JSON.parse(encoded), JSON.parse(read(file)), `model.json encoded as ${version} JSON`);
      }
    }
    for (const file of documentFiles(dir)) {
      const model = decode(file);
      assert.deepEqual(JSON.parse(GraphSpec.Json.encodeToString(model)), JSON.parse(read(json)), `${basename(file)} encoded as JSON`);
      assert.equal(GraphSpec.Yaml.encodeToString(model), withoutWholeFloatZero(read(yaml)), `${basename(file)} encoded as YAML`);
    }
    assert.deepEqual([...validate(decode(json), "core")], [], "core issues");
  });
}

for (const set of caseDirs("validate")) {
  for (const dir of caseDirs(`validate/${basename(set)}`)) {
    test(`validate/${basename(set)}/${basename(dir)}`, () => {
      const expected = sorted(JSON.parse(read(join(dir, "issues.json"))));
      for (const input of ["input.json", "input.yaml"]) {
        const issues = validate(decode(join(dir, input)), basename(set));
        for (const issue of issues) {
          assert.ok(issue.message.trim(), `issue ${issue.code} has a message`);
          assert.ok(issue.path != null, `issue ${issue.code} has a path`);
        }
        assert.deepEqual(sorted(issues.map(validationIssue)), expected, `issues for ${input} with set ${basename(set)}`);
      }
    });
  }
}

for (const dir of caseDirs("convert")) {
  test(`convert/${basename(dir)}`, () => {
    const properties = join(dir, "properties.json");
    const columns = join(dir, "columns.json");
    for (const [from, to, target] of [
      [properties, columns, MappingIdentification.COLUMNS],
      [columns, properties, MappingIdentification.PROPERTIES],
    ]) {
      const converted = GraphModel.convertMappingIdentification(decode(from), target);
      assert.deepEqual(JSON.parse(GraphSpec.Json.encodeToString(converted)), JSON.parse(read(to)), `${basename(from)} converted`);
    }
  });
}
