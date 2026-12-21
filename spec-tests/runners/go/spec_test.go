// Package spectests runs the Go library against the spec tests under spec-tests/cases at the repository root.
//
// The Go library works with JSON only, so YAML inputs and expected files are skipped. It also has no
// bulk_importable validation set, so those cases are skipped.
package spectests

import (
	"encoding/json"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"testing"

	"github.com/neo4j/ontology-graph-spec/go/v3/mapping"
	"github.com/neo4j/ontology-graph-spec/go/v3/migration"
	"github.com/neo4j/ontology-graph-spec/go/v3/model"
	"github.com/neo4j/ontology-graph-spec/go/v3/validation"
	"github.com/stretchr/testify/require"
)

const cases = "../../cases"

func TestDocuments(t *testing.T) {
	for _, dir := range caseDirs(t, "documents") {
		t.Run(filepath.Base(dir), func(t *testing.T) {
			// Note: the Go library currently decodes a document as written, so each form must
			// round-trip to itself and validate clean, rather than encode to the canonical model.json
			files, err := filepath.Glob(filepath.Join(dir, "*.json"))
			require.NoError(t, err)
			// `as-<version>.json` is what model.json is encoded as when targeting that older spec version
			olderVersions, err := filepath.Glob(filepath.Join(dir, "as-*.json"))
			require.NoError(t, err)
			for _, file := range olderVersions {
				version := strings.TrimSuffix(strings.TrimPrefix(filepath.Base(file), "as-"), ".json")
				encoded, err := migration.FromGraphSpec(decode(t, filepath.Join(dir, "model.json")), migration.ModelTypeGraphSpec, migration.ModelVersion(version))
				require.NoError(t, err)
				require.JSONEq(t, read(t, file), encoded, "model.json encoded as %s", version)
			}
			for _, file := range files {
				if strings.HasPrefix(filepath.Base(file), "as-") {
					continue
				}
				if !strings.Contains(read(t, file), "/"+string(migration.ModelVersionGraphSpecLatest)+"/schema.json") {
					// Forms written in an older spec version are migrated, as they may use fields the Go model
					// no longer has, so they can't round-trip as written. They encode to the canonical model.json.
					graph, err := migration.ToGraphSpec(read(t, file), migration.ModelTypeGraphSpec)
					require.NoError(t, err)
					encoded, err := json.Marshal(graph)
					require.NoError(t, err)
					require.JSONEq(t, read(t, filepath.Join(dir, "model.json")), string(encoded), "%s migrated", filepath.Base(file))
					issues, err := validation.Validate(graph, validation.SetCore)
					require.NoError(t, err)
					require.Empty(t, issues, "%s core issues", filepath.Base(file))
					continue
				}
				graph := decode(t, file)

				encoded, err := json.Marshal(graph)
				require.NoError(t, err)
				require.JSONEq(t, read(t, file), string(encoded), "%s round trip", filepath.Base(file))

				issues, err := validation.Validate(graph, validation.SetCore)
				require.NoError(t, err)
				require.Empty(t, issues, "%s core issues", filepath.Base(file))
			}
		})
	}
}

func TestValidate(t *testing.T) {
	type validationIssue struct {
		Code    string            `json:"code"`
		Path    *string           `json:"path"`
		Details map[string]string `json:"details"`
	}

	for _, set := range caseDirs(t, "validate") {
		for _, dir := range caseDirs(t, filepath.Join("validate", filepath.Base(set))) {
			name := filepath.Base(set) + "/" + filepath.Base(dir)
			t.Run(name, func(t *testing.T) {
				if filepath.Base(set) == "bulk_importable" {
					t.Skip("the Go library deliberately has no bulk_importable set")
				}
				// The Go library has no YAML decoder, so only input.json is validated.
				issues, err := validation.Validate(decode(t, filepath.Join(dir, "input.json")), validation.Set(filepath.Base(set)))
				require.NoError(t, err)

				actual := make([]validationIssue, 0, len(issues))
				for _, issue := range issues {
					require.NotEmpty(t, issue.Message, "issue %s has a message", issue.Code)
					require.NotEmpty(t, issue.Path, "issue %s has a path", issue.Code)
					path := issue.Path
					actual = append(actual, validationIssue{Code: issue.Code, Path: &path, Details: nonNil(issue.Details)})
				}

				var expected []validationIssue
				require.NoError(t, json.Unmarshal([]byte(read(t, filepath.Join(dir, "issues.json"))), &expected))
				for i := range expected {
					expected[i].Details = nonNil(expected[i].Details)
				}

				require.ElementsMatch(t, expected, actual, "issues for set %s", filepath.Base(set))
			})
		}
	}
}

func TestConvert(t *testing.T) {
	for _, dir := range caseDirs(t, "convert") {
		t.Run(filepath.Base(dir), func(t *testing.T) {
			properties := filepath.Join(dir, "properties.json")
			columns := filepath.Join(dir, "columns.json")
			for _, c := range []struct {
				from, to string
				target   mapping.Identification
			}{
				{properties, columns, mapping.IdentificationColumns},
				{columns, properties, mapping.IdentificationProperties},
			} {
				converted, err := mapping.ConvertIdentification(decode(t, c.from), c.target)
				require.NoError(t, err)
				encoded, err := json.Marshal(converted)
				require.NoError(t, err)
				require.JSONEq(t, read(t, c.to), string(encoded), "%s converted to %s", filepath.Base(c.from), c.target)
			}
		})
	}
}

func caseDirs(t *testing.T, path string) []string {
	t.Helper()
	entries, err := os.ReadDir(filepath.Join(cases, path))
	require.NoError(t, err)
	var dirs []string
	for _, entry := range entries {
		if entry.IsDir() {
			dirs = append(dirs, filepath.Join(cases, path, entry.Name()))
		}
	}
	sort.Strings(dirs)
	return dirs
}

func decode(t *testing.T, file string) model.GraphModel {
	t.Helper()
	var graph model.GraphModel
	require.NoError(t, json.Unmarshal([]byte(read(t, file)), &graph))
	return graph
}

func read(t *testing.T, file string) string {
	t.Helper()
	raw, err := os.ReadFile(file)
	require.NoError(t, err)
	return string(raw)
}

func nonNil(details map[string]string) map[string]string {
	if details == nil {
		return map[string]string{}
	}
	return details
}
