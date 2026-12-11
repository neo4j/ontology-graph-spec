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
package org.neo4j.spec.graph.validate.node;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.node.Node;
import org.neo4j.spec.graph.validate.Issue;

/**
 * A node mapping must have identifying properties or columns, and its identifying properties may only contain the
 * node's own properties.
 */
public final class NodeMappingKey implements NodeValidation {
    public static final NodeMappingKey INSTANCE = new NodeMappingKey();

    private NodeMappingKey() {}

    @Override
    public void validateNode(GraphModel model, String nodeId, Node node, List<Issue> issues) {
        for (var item : LocatedNodeMappings.findNodeMappings(model, nodeId)) {
            var mappingId = item.getMappingId();
            var index = item.getIndex();
            var nodeMapping = item.getMapping();
            if (nodeMapping.getIdentifyingProperties().isEmpty()
                    && nodeMapping.getIdentifyingColumns().isEmpty()) {
                issues.add(new Issue(
                        "missing_node_mapping_key",
                        "Node '" + nodeId + "' has no mapping key defined",
                        Issue.jsonPointerOf(
                                "extensions", "data_source_mappings", mappingId, index, "identifying_properties")));
            }
            var key = nodeMapping.getIdentifyingProperties();
            for (int keyIndex = 0; keyIndex < key.size(); keyIndex++) {
                var propertyId = key.get(keyIndex);
                if (node.getProperties().containsKey(propertyId)) {
                    continue;
                }
                Map<String, String> details = new LinkedHashMap<>();
                details.put("node", nodeId);
                details.put("property", propertyId);
                issues.add(new Issue(
                        "invalid_node_mapping_key",
                        "Mapping key '" + propertyId + "' is not a property of node '" + nodeId + "'",
                        Issue.jsonPointerOf(
                                "extensions",
                                "data_source_mappings",
                                mappingId,
                                index,
                                "identifying_properties",
                                keyIndex),
                        details));
            }
        }
    }
}
