/*
 * Copyright (c) "Neo4j"
 * Neo4j Sweden AB [https://neo4j.com]
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.neo4j.spec.graph.validate.relationship;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.RelationshipMapping;

public final class LocatedRelationshipMappings {
    private LocatedRelationshipMappings() {}

    public static final class Located {
        private final String mappingId;
        private final int index;
        private final RelationshipMapping mapping;

        Located(String mappingId, int index, RelationshipMapping mapping) {
            this.mappingId = mappingId;
            this.index = index;
            this.mapping = mapping;
        }

        public String getMappingId() {
            return mappingId;
        }

        public int getIndex() {
            return index;
        }

        public RelationshipMapping getMapping() {
            return mapping;
        }
    }

    /**
     * Finds every mapping of {@code relationshipId} along with where each lives in the model's mappings.
     */
    public static List<Located> findRelationshipMappings(GraphModel model, String relationshipId) {
        List<Located> found = new ArrayList<>();
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                var mapping = mappings.get(index);
                if (mapping instanceof RelationshipMapping
                        && Objects.equals(((RelationshipMapping) mapping).getRelationship(), relationshipId)) {
                    found.add(new Located(entry.getKey(), index, (RelationshipMapping) mapping));
                }
            }
        }
        return found;
    }
}
