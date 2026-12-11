package migration

import (
	"encoding/json"
	"fmt"

	"github.com/neo4j/ontology-graph-spec/go/v2/internal/bridge"
	"github.com/neo4j/ontology-graph-spec/go/v2/model"
)

// VersionError is returned, wrapped or not, when a model's spec version is missing, malformed, or has no migration
// path to the requested version. Detect it with errors.As:
//
//	var versionErr *migration.VersionError
//	if errors.As(err, &versionErr) { ... }
type VersionError = bridge.VersionError

type ModelType string
type ModelVersion string

const (
	ModelTypeDataModel        ModelType = "data_model"
	ModelTypeDataModelWrapped ModelType = "data_model_wrapped"
	ModelTypeImportSpec       ModelType = "import_spec"
	ModelTypeGraphSpec        ModelType = "graph_spec"

	ModelVersionGraphSpecLatest ModelVersion = "3.0.0"
	ModelVersionGraphSpecV20    ModelVersion = "2.0.0"
	ModelVersionGraphSpecV12    ModelVersion = "1.2.0"
	ModelVersionGraphSpecV1     ModelVersion = "1.0.0"
	ModelVersionDataModelV23    ModelVersion = "2.3.0"
	ModelVersionDataModelV24    ModelVersion = "2.4.0"
	ModelVersionDataModelV30    ModelVersion = "3.0.0"
	ModelVersionImportSpecV1    ModelVersion = "1.0.0"
)

// ToGraphSpec returns the provided [jsonModel] migrated to the latest graph model representation.
// The input model should be a JSON string matching the provided [modelType]. If the migration path
// from [modelType] to graph model is not supported or the input model is malformed an error will
// be returned.
func ToGraphSpec(jsonModel string, modelType ModelType) (model.GraphModel, error) {
	res, err := bridge.Call(bridge.Migrate, []byte(jsonModel), string(modelType), string(ModelTypeGraphSpec), string(ModelVersionGraphSpecLatest))
	if err != nil {
		return model.GraphModel{}, err
	}

	var graph model.GraphModel
	if err := json.Unmarshal(res, &graph); err != nil {
		return model.GraphModel{}, fmt.Errorf("failed to unmarshal into graph model: %s", err)
	}
	return graph, nil
}

// FromGraphSpec returns the provided graph-spec [model] migrated to the target model. The returned
// model is a JSON string. If the migration path from graph-spec to [targetType]:[targetVersion] is
// not supported or the input model is invalid an error will be returned.
func FromGraphSpec(model model.GraphModel, targetType ModelType, targetVersion ModelVersion) (string, error) {
	bytes, err := json.Marshal(model)
	if err != nil {
		return "", err
	}
	res, err := bridge.Call(bridge.Migrate, bytes, string(ModelTypeGraphSpec), string(targetType), string(targetVersion))
	if err != nil {
		return "", err
	}
	return string(res), nil
}
