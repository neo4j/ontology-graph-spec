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
package org.neo4j.spec.graph.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.neo4j.spec.graph.model.GraphModel;
import org.neo4j.spec.graph.model.node.Node;

class ValidationTreeTest {

    @Test
    void combinedSetsThatShareValidatorsReportEachIssueOnce() {
        GraphModel model = GraphModel.builder("1.0", "test")
                .nodes(Map.of(
                        "person", Node.builder().aliases(List.of("p", "p")).build()))
                .relationships(Map.of())
                .build();
        List<Validation> combined = new ArrayList<>(Validations.core());
        combined.addAll(Validations.all());

        List<Issue> once = model.validate(Validations.core());
        List<Issue> issues = model.validate(combined);

        assertFalse(once.isEmpty());
        assertEquals(once, issues.subList(0, once.size()));
        assertEquals(new ArrayList<>(new LinkedHashSet<>(issues)), issues);
    }
}
