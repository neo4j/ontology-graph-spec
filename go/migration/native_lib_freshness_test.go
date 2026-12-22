package migration_test

import (
	"testing"

	"github.com/neo4j/ontology-graph-spec/go/v3/migration"
	"github.com/stretchr/testify/require"
)

// The Go library runs on the Kotlin/Native binaries committed under go/internal/bridge/lib. Those binaries are
// only rebuilt by update-native-libs.yaml, which runs on demand on a feature branch and refuses main. A Kotlin
// migration can therefore change behaviour while the committed binaries keep the old one, and the Go runner
// silently tests yesterday's code.
//
// This probe pins one observable behaviour so staleness fails here instead of drifting unnoticed. It is a hook:
// when a Kotlin migration change is meant to be visible from Go, extend it with an assertion on the new
// behaviour, so the next stale binary is caught by the test suite rather than by a puzzling bug report.
func TestCommittedNativeLibsMigrateDataModelToGraphSpec(t *testing.T) {
	raw, err := testdata.ReadFile("testdata/northwind.json")
	require.NoError(t, err)

	graph, err := migration.ToGraphSpec(string(raw), migration.ModelTypeDataModel)
	require.NoError(t, err, "committed native libs are likely stale: dm3 to graph spec failed")

	require.NotNil(t, graph.Nodes, "committed native libs are likely stale: graph spec has no nodes")
	require.NotEmpty(t, *graph.Nodes, "committed native libs are likely stale: graph spec has no nodes")

	for key, node := range *graph.Nodes {
		require.NotNil(t, node.Labels, "committed native libs are likely stale: node %q has no labels", key)
		require.NotNil(t, node.Labels.Identifier, "committed native libs are likely stale: node %q has no identifier label", key)
	}
}
