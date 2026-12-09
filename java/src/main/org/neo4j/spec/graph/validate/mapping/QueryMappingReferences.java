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
package org.neo4j.spec.graph.validate.mapping;

import java.util.List;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.QueryMapping;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/** A query mapping must query a table that exists. */
public final class QueryMappingReferences implements Validation {
    public static final QueryMappingReferences INSTANCE = new QueryMappingReferences();

    private QueryMappingReferences() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var listId = entry.getKey();
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                if (!(mappings.get(index) instanceof QueryMapping mapping)) {
                    continue;
                }
                if (!model.getExtensions().getDataSourceTables().containsKey(mapping.getTable())) {
                    issues.add(new Issue(
                            "missing_query_mapping_table",
                            "Missing table with id '" + mapping.getTable() + "' for query mapping",
                            Issue.jsonPointerOf("extensions", "data_source_mappings", listId, index, "table")));
                }
            }
        }
    }
}
