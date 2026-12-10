module github.com/neo4j/ontology-graph-spec/spec-tests/runners/go

go 1.25.6

// The library is always the local checkout (the replace below, and go.work): a major version is
// only published once the release workflow tags it.
require (
	github.com/neo4j/ontology-graph-spec/go/v2 v2.0.0
	github.com/stretchr/testify v1.10.0
)

require (
	github.com/davecgh/go-spew v1.1.1 // indirect
	github.com/ebitengine/purego v0.11.3 // indirect
	github.com/pmezard/go-difflib v1.0.0 // indirect
	gopkg.in/yaml.v3 v3.0.1 // indirect
)

replace github.com/neo4j/ontology-graph-spec/go/v2 => ../../../go
