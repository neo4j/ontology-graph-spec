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

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonUnquotedLiteral

/**
 * Writes numbers with the text Java's `Double.toString` and `Float.toString` give, so every platform and
 * library writes the same documents: `1.2345678E7`, `1.0E-4` but `0.001` and `100.0`.
 * Kotlin/JS would otherwise write `12345678` and `0.0001`, and widen a [Float] to its [Double] digits.
 */
internal object JavaNumbers {
    private const val MAX_FLOAT_DIGITS = 9

    fun toString(value: Double): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return if (1.0 / value < 0) "-0.0" else "0.0"
        return layout(value < 0, decimal(value.toString()))
    }

    fun toString(value: Float): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0f) return if (1f / value < 0) "-0.0" else "0.0"
        val shortest = decimal(value.toDouble().toString())
        for (precision in 1..MAX_FLOAT_DIGITS) {
            val rounded = shortest.round(precision)
            if ("${rounded.digits[0]}.${rounded.digits.drop(1).ifEmpty { "0" }}E${rounded.exponent}".toFloat() ==
                kotlin.math.abs(value)
            ) {
                return layout(value < 0, rounded)
            }
        }
        return layout(value < 0, shortest)
    }

    /** The significant [digits] without leading or trailing zeros of `d.ddd × 10^exponent`. */
    private class Decimal(val digits: String, val exponent: Int) {
        fun round(precision: Int): Decimal {
            if (digits.length <= precision) return this
            val kept = digits.substring(0, precision).toCharArray()
            if (digits[precision] < '5') return Decimal(kept.concatToString().trimEnd('0').ifEmpty { "0" }, exponent)
            var index = precision - 1
            while (index >= 0 && kept[index] == '9') {
                kept[index] = '0'
                index--
            }
            if (index < 0) return Decimal("1", exponent + 1)
            kept[index] = kept[index] + 1
            return Decimal(kept.concatToString().trimEnd('0'), exponent)
        }
    }

    /** Reads the digits and exponent from any plain or scientific spelling of a positive or negative number. */
    private fun decimal(text: String): Decimal {
        val unsigned = text.removePrefix("-")
        val marker = unsigned.indexOfFirst { it == 'e' || it == 'E' }
        val mantissa = if (marker < 0) unsigned else unsigned.substring(0, marker)
        val exponent = if (marker < 0) 0 else unsigned.substring(marker + 1).removePrefix("+").toInt()
        val point = mantissa.indexOf('.').let { if (it < 0) mantissa.length else it }
        val all = mantissa.replace(".", "")
        val leading = all.indexOfFirst { it != '0' }
        val digits = all.substring(leading).trimEnd('0').ifEmpty { "0" }
        return Decimal(digits, point - leading - 1 + exponent)
    }

    private fun layout(negative: Boolean, decimal: Decimal): String {
        val (digits, exponent) = decimal.digits to decimal.exponent
        val sign = if (negative) "-" else ""
        return sign + when {
            exponent in 0..6 -> {
                val whole = digits.padEnd(exponent + 1, '0').substring(0, exponent + 1)
                val fraction = digits.drop(exponent + 1).ifEmpty { "0" }
                "$whole.$fraction"
            }
            exponent in -3..-1 -> "0." + "0".repeat(-exponent - 1) + digits
            else -> "${digits[0]}.${digits.drop(1).ifEmpty { "0" }}E$exponent"
        }
    }
}

/** Encodes a finite [value] as its Java text in JSON, anything else as the encoder normally would. */
internal fun Encoder.encodeJavaDouble(value: Double) {
    if (this is JsonEncoder && value.isFinite()) {
        encodeJsonElement(JsonUnquotedLiteral(JavaNumbers.toString(value)))
    } else {
        encodeDouble(value)
    }
}

internal fun Encoder.encodeJavaFloat(value: Float) {
    if (this is JsonEncoder && value.isFinite()) {
        encodeJsonElement(JsonUnquotedLiteral(JavaNumbers.toString(value)))
    } else {
        encodeFloat(value)
    }
}

/** A [Double] that is written as Java writes it. */
internal object JavaDoubleSerializer : KSerializer<Double> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("JavaDouble", PrimitiveKind.DOUBLE)

    override fun serialize(encoder: Encoder, value: Double) = encoder.encodeJavaDouble(value)

    override fun deserialize(decoder: Decoder): Double = decoder.decodeDouble()
}

/** A [Float] that is written as Java writes it. */
internal object JavaFloatSerializer : KSerializer<Float> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("JavaFloat", PrimitiveKind.FLOAT)

    override fun serialize(encoder: Encoder, value: Float) = encoder.encodeJavaFloat(value)

    override fun deserialize(decoder: Decoder): Float = decoder.decodeFloat()
}
