# Agent Instructions

## Non-negotiables

- Any change to this repository that would make the docs pages stale MUST update the pages under `docs/` in the same change.
- Any change that alters what the format covers (fields, constraints, cardinality, validation behavior) MUST update the coverage tables in `docs/modules/format/pages/interoperability.adoc` and the interoperability summary in `README.md` in the same change.
- All libraries should be kept in sync. Any change to a single library (e.g. the `java/` library) MUST also be implemented in the other libraries. 
- Any change to `spec-tests/` or to any library (`src/`, `java/`, `go/`, `rust/`) MUST be followed by running every spec-tests runner, not just the one for the language you changed. All of them must pass before the change is done. See [Running the spec-tests](#running-the-spec-tests).

## Running the spec-tests

Run from the repository root:

```bash
./gradlew :spec-tests-kotlin:test                     # Kotlin (reference)
./gradlew :spec-tests-java:test                       # Kotlin JVM target, from Java
./gradlew :spec-tests-java:test -Pogs.artifact=java   # native Java library
./gradlew jsNodeProductionLibraryDistribution && (cd spec-tests/runners/js && npm install && npm test)   # JS
(cd spec-tests/runners/go && go test ./...)           # Go
(cd spec-tests/runners/rust && cargo test)            # Rust
```

The Go library runs on the committed Kotlin/Native libs in `go/internal/bridge/lib`, so the Go runner does not see Kotlin changes until those libs are rebuilt (see `.github/workflows/update-native-libs.yaml`). See `spec-tests/README.md` for how cases are added and expected files regenerated.

## Running and previewing the docs

The documentation is an Antora site living in `docs/`. To work on it:

```bash
cd docs
npm install
npm start
```

`npm start` builds the site and serves it at http://localhost:8000, rebuilding and restarting the server on changes.

Other useful commands (run from `docs/`):

- `npm run build:preview` — build the site once and exit
- `npm run serve` — serve an existing build at http://localhost:8000

Do not use `npm run build` to just build the site: its `postbuild` script starts the server and never exits.
