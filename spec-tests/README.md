# Spec tests

Language-neutral test cases that every ontology-graph-spec library must pass. A case is a directory of JSON and YAML
files, and each library has a small runner that maps the cases onto its own API. The Kotlin JVM library is the
reference: its runner regenerates the expected files, which are reviewed and committed like any other change.

```
spec-tests/
  cases/
    documents/<name>/              model.json, model.yaml and alternative forms such as shorthand.yaml
    validate/<set>/<name>/         input.json, input.yaml and expected issues.json
    convert/<name>/                properties.json and columns.json, the same mappings identified both ways
    schema-rejected/<name>.json    documents the JSON Schema rejects
  runners/
    kotlin/                        the reference, built against this project, regenerates expected files
    go/ java/ js/ rust/            each consuming a local build or a published version
```

## Cases

### Valid Model Decoding & Encoding

Each case is formed of a valid longhand model in both JSON and YAML formats (`model.json` and `model.yaml`), and 
optional other JSON/YAML files in the same directoy, representing the same model written differently (e.g. shorthand).

**Tests assert:**
* Decoding any JSON or YAML file then encoding gives `model.json` or `model.yaml`
* Core validation returns no issues
* Encoding `model.json` for an older spec version gives each `as-<version>.json` or `as-<version>.yaml` in the
  directory (e.g. `as-1.2.0.json`), which exercises the reverse migrations. `as-*` files are not decoded as
  alternative forms of the model, so reverse migrations may be lossy.
* The reference (Kotlin) runner checks each JSON file against the JSON Schema

> [!NOTE]
> `float-formats` pins the number text for floats from 0.001 up to 10 million, which every library writes the same
> way, except that the JavaScript library drops the `.0` from a whole float (its runner compares with that
> normalised). Numbers outside that range, integers beyond 64 bits and
> quoted numbers are written or read differently between libraries, see the "Numbers" section of the libraries docs.
> `lenient-scalars` has no JSON alternative as the JSON Schema rejects numbers for strings; YAML reads them as strings.
> Decode errors can't be written as cases, they're unit tests in `ScalarDecodingTest`.

> [!NOTE]
> The `sample-*` cases are the sample models shown in the UI. Each `shorthand.json` is a verbatim copy from the 
> upx project. 

> [!NOTE]
> An alternative form may be written in an older spec version, which is migrated when decoded. The `shorthand.json`
> files and `mapping-identifiers/legacy-1.2.0.*` cover the migration of mapping `key`, `from_node` and `to_node` to
> `identifying_properties`, `from_node_identifier` and `to_node_identifier`. `property-names/legacy-1.2.0.json` covers
> re-keying properties by `name` and updating their references.

### Validation

Each case is formed of an input model and a list of expected validation issues (codes and paths only - not messages).

**Tests assert:**
* The input model is successfully parsed and validation returns the expected list of issues

### Mapping conversion

Each case holds the same model with its data source mappings identified by properties (`properties.json`) and by
columns (`columns.json`).

**Tests assert:**
* Converting `properties.json` to column identification gives `columns.json`
* Converting `columns.json` to property identification gives `properties.json`

Conversion failures (an identifying property or column with no mapping, or an end node without exactly one node
mapping in the set) are covered by each library's unit tests.

### Schema rejection

Each case is a JSON document in the latest spec version that breaks the JSON Schema in one way, such as a missing
required field, an unknown field or an extension in the wrong place.

**Tests assert:**
* Validating the document against the JSON Schema reports at least one error

Only the runners with a JSON Schema validator check these (Kotlin and Rust). The libraries ignore unknown fields when
decoding, and fail to decode a document missing a required field, so neither shows up as a validation issue.

## Running

```bash
# Kotlin, add -PspecTests.update=true to regenerate the expected files
./gradlew :spec-tests-kotlin:test

# Go, local checkout via go.work; GOWORK=off uses the version in go.mod
cd spec-tests/runners/go && go test ./...

# Kotlin JVM target
./gradlew :spec-tests-java:test

# Native Java port
./gradlew :spec-tests-java:test -Pogs.artifact=java  

# JS, local build by default; npm install @neo4j/ontology-graph-spec@<version> --no-save uses a published one
./gradlew jsNodeProductionLibraryDistribution
cd spec-tests/runners/js && npm install && npm test

# Rust, local checkout via a path dependency
cd spec-tests/runners/rust && cargo test
```

To add a case, create its directory and input, regenerate the expected files with the Kotlin runner, review them, and
run every runner.
