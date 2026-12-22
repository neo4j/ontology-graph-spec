package migration

import (
	"strings"
	"testing"

	"github.com/neo4j/ontology-graph-spec/go/v3/internal/bridge"
)

// The Go library runs on the Kotlin/Native binaries committed under go/internal/bridge/lib. If a Kotlin
// migration changes behaviour without rebuilding them (update-native-libs.yaml), Go silently keeps the
// old behaviour. This probe pins one observable behaviour of the flat data model migration so staleness
// fails here instead of drifting unnoticed.
const flatDm3ProbeInput = `{
  "schema": "https://neo4j.com/docs/ontology-graph-spec/3.0.0/schema.json",
  "version": "1.0.0",
  "id": "probe",
  "nodes": {
    "n1": {
      "labels": {"identifier": "Person"},
      "properties": {},
      "extensions": {"display": {"x": 12.5, "y": -7}}
    }
  }
}`

func TestFlatDataModelKeepsNodePositions(t *testing.T) {
	out, err := bridge.Call(bridge.Migrate, []byte(flatDm3ProbeInput), "graph_spec", "data_model", "3.0.0")
	if err != nil {
		t.Fatalf("migrate: %v", err)
	}
	s := string(out)
	if !strings.Contains(s, "visualisation") {
		t.Fatalf("flat dm3 has no visualisation; committed native libs are likely stale: %s", s)
	}
	if !strings.Contains(s, `"y":-7`) {
		t.Fatalf("flat dm3 has no y position; committed native libs are likely stale: %s", s)
	}
}
