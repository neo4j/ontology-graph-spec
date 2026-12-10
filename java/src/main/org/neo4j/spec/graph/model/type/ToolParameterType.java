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
package org.neo4j.spec.graph.model.type;

/** The type of a tool parameter, a subset of the Neo4j property types. */
public enum ToolParameterType {
    STRING("STRING"),
    INTEGER("INTEGER"),
    FLOAT("FLOAT"),
    BOOLEAN("BOOLEAN"),
    LIST_STRING("LIST<STRING>"),
    LIST_INTEGER("LIST<INTEGER>"),
    LIST_FLOAT("LIST<FLOAT>"),
    LIST_BOOLEAN("LIST<BOOLEAN>");

    private final String value;

    ToolParameterType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ToolParameterType fromString(String string) {
        for (ToolParameterType type : values()) {
            if (type.value.equals(string)) {
                return type;
            }
        }
        return null;
    }

    public static String toString(ToolParameterType type) {
        return type.value;
    }
}
