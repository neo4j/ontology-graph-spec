# Agent Instructions

## Non-negotiables

- Any change to this repository that would make the docs pages stale MUST update the pages under `docs/` in the same change.
- Any change that alters what the format covers (fields, constraints, cardinality, validation behavior) MUST update the coverage tables in `docs/modules/format/pages/interoperability.adoc` and the interoperability summary in `README.md` in the same change.
- A new feature or behaviour change in one library MUST land in every library in the same change. This covers anything a spec-test can observe: decoding, encoding, and validation codes, paths and details. Refactors and language-specific API choices do not need to be mirrored. Kotlin (`src/`), native Java (`java/`) and Rust (`rust/`) are separate implementations. Go (`go/`) and JS are built from Kotlin, so they need the Kotlin/Native libs rebuilt or the Go models regenerated, not hand-written logic.
- Any change to `spec-tests/` or to any library (`src/`, `java/`, `go/`, `rust/`) MUST be followed by running every spec-tests runner, not just the one for the language you changed. All of them must pass before the change is done. See [Running the spec-tests](#running-the-spec-tests).
- Every migration MUST work in both directions: when adding a migration between two spec versions, add the reverse one
  as well (for a format change that older versions can't express, reject it with a clear error), in every library, with
  tests for both. This applies to a no-op migration too: register `GraphSpecNoOpMigration` both ways.
- If the schema changes and its current version is already released, bump the spec version. See `docs/RELEASING.md`.
- Before finishing, run the same checks CI runs for every library you changed (see `.github/workflows/validate-*.yaml`), including `cargo fmt --check` and `cargo clippy --all-targets -- -D warnings` for Rust.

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
