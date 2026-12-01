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
package org.neo4j.spec.graph.codec.format

import kotlin.test.Test
import kotlin.test.assertEquals

/** The text is what Java writes on every platform, including Kotlin/JS where `toString` differs. */
class JavaNumbersTest {

    @Test
    fun `doubles use scientific notation from 1e7 and below 1e-3`() {
        val expected = mapOf(
            12345678.0 to "1.2345678E7",
            1.0E7 to "1.0E7",
            9999999.0 to "9999999.0",
            9999999.5 to "9999999.5",
            1.23456789E8 to "1.23456789E8",
            1.0E-5 to "1.0E-5",
            1.0E-4 to "1.0E-4",
            0.00012345 to "1.2345E-4",
            0.001 to "0.001",
            0.0123 to "0.0123",
            0.5 to "0.5",
            100.0 to "100.0",
            1.0 to "1.0",
            0.30000000000000004 to "0.30000000000000004",
            1.5E300 to "1.5E300",
            1.0E22 to "1.0E22",
            9.223372036854776E18 to "9.223372036854776E18",
            -12345678.5 to "-1.23456785E7",
            -1.0E-5 to "-1.0E-5",
            -2.5 to "-2.5",
            0.0 to "0.0",
            -0.0 to "-0.0"
        )
        for ((value, text) in expected) {
            assertEquals(text, JavaNumbers.toString(value), "$value")
        }
    }

    @Test
    fun `floats use their own shortest digits`() {
        val expected = mapOf(
            1.0E-4f to "1.0E-4",
            0.1f to "0.1",
            0.001f to "0.001",
            1.5f to "1.5",
            100.0f to "100.0",
            12345678.0f to "1.2345678E7",
            1.0E7f to "1.0E7",
            3.4028235E38f to "3.4028235E38",
            16777216.0f to "1.6777216E7",
            -0.25f to "-0.25",
            0.0f to "0.0"
        )
        for ((value, text) in expected) {
            assertEquals(text, JavaNumbers.toString(value), "$value")
        }
    }
}
