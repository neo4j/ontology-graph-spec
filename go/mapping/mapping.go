// Package mapping converts the data source mappings of a model between identification by properties and by columns.
package mapping

import (
	"encoding/json"
	"fmt"

	"github.com/neo4j/ontology-graph-spec/go/v2/internal/bridge"
	"github.com/neo4j/ontology-graph-spec/go/v2/model"
)

// Identification is how node and relationship mappings identify rows.
type Identification string

const (
	// IdentificationProperties identifies rows by the ids of mapped properties: identifying_properties and node_property.
	IdentificationProperties Identification = "properties"
	// IdentificationColumns identifies rows by source columns: identifying_columns and node_column.
	IdentificationColumns Identification = "columns"
)

// ConvertIdentification returns a copy of the model whose node and relationship mappings identify rows by target.
// Property ids are swapped for the columns mapped to them, or columns for the first property mapped from them, and
// relationship node identifiers are resolved through the single node mapping of the end node in the same mapping set.
// It fails when a property or column has no counterpart, or an end node doesn't have exactly one node mapping in the
// set.
func ConvertIdentification(graph model.GraphModel, target Identification) (model.GraphModel, error) {
	bytes, err := json.Marshal(graph)
	if err != nil {
		return model.GraphModel{}, err
	}
	res, err := bridge.Call(bridge.ConvertMappingIdentification, bytes, string(target))
	if err != nil {
		return model.GraphModel{}, err
	}
	var converted model.GraphModel
	if err := json.Unmarshal(res, &converted); err != nil {
		return model.GraphModel{}, fmt.Errorf("error parsing converted model: %w", err)
	}
	return converted, nil
}
