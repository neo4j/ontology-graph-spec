package mapping_test

import (
	"encoding/json"
	"fmt"
	"testing"

	"github.com/neo4j/ontology-graph-spec/go/v2/mapping"
	"github.com/neo4j/ontology-graph-spec/go/v2/model"
	"github.com/stretchr/testify/require"
)

const graph = `{
	"schema": "https://neo4j.com/docs/ontology-graph-spec/2.0.0/schema.json",
	"version": "1",
	"id": "test",
	"nodes": { "n": { "properties": { "id": { "type": "STRING" } } } },
	"extensions": {
		"data_source_mappings": {
			"load": [
				{
					"type": "NODE",
					"node": "n",
					"table": "t",
					"properties": { "id": { "column": "id_col" } },
					"identifying_%s": ["%s"]
				}
			]
		}
	}
}`

func decode(t *testing.T, raw string) model.GraphModel {
	t.Helper()
	var graph model.GraphModel
	require.NoError(t, json.Unmarshal([]byte(raw), &graph))
	return graph
}

func TestConvertIdentification(t *testing.T) {
	properties := decode(t, sprintf("properties", "id"))
	columns, err := mapping.ConvertIdentification(properties, mapping.IdentificationColumns)
	require.NoError(t, err)

	encoded, err := json.Marshal(columns)
	require.NoError(t, err)
	require.Contains(t, string(encoded), `"identifying_columns":["id_col"]`)

	back, err := mapping.ConvertIdentification(columns, mapping.IdentificationProperties)
	require.NoError(t, err)
	require.Equal(t, properties, back)
}

func TestConvertIdentificationFailure(t *testing.T) {
	_, err := mapping.ConvertIdentification(decode(t, sprintf("columns", "other")), mapping.IdentificationProperties)
	require.ErrorContains(t, err, "Column 'other' of mapping 0 of 'load' isn't mapped to a property")
}

func sprintf(style, value string) string {
	return fmt.Sprintf(graph, style, value)
}
