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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.extension.mapping.NodeMapping;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.validate.Issue;
import org.neo4j.spec.graph.validate.Validation;

/** The key of a node mapping identifies the node so may only contain the node's own properties. */
public final class NodeMappingKeyProperties implements Validation {
    public static final NodeMappingKeyProperties INSTANCE = new NodeMappingKeyProperties();

    private NodeMappingKeyProperties() {}

    @Override
    public void validate(GraphModel model, List<Issue> issues) {
        for (var entry : model.getExtensions().getDataSourceMappings().entrySet()) {
            var listId = entry.getKey();
            var mappings = entry.getValue();
            for (int index = 0; index < mappings.size(); index++) {
                if (!(mappings.get(index) instanceof NodeMapping mapping)) {
                    continue;
                }
                Node node = model.getNodes().get(mapping.getNode());
                if (node == null) {
                    continue;
                }
                var key = mapping.getKey();
                for (int keyIndex = 0; keyIndex < key.size(); keyIndex++) {
                    String propertyId = key.get(keyIndex);
                    if (!node.getProperties().containsKey(propertyId)) {
                        Map<String, String> details = new LinkedHashMap<>();
                        details.put("node", mapping.getNode());
                        details.put("property", propertyId);
                        issues.add(new Issue(
                                "invalid_node_mapping_key",
                                "Mapping key '" + propertyId + "' is not a property of node '" + mapping.getNode()
                                        + "'",
                                Issue.jsonPointerOf(
                                        "extensions", "data_source_mappings", listId, index, "key", keyIndex),
                                details));
                    }
                }
            }
        }
    }
}
