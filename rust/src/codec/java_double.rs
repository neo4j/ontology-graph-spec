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

//! Writes doubles exactly as the reference's `Double.toString` does: the shortest decimal that
//! round-trips, in plain notation for exponents in [-3, 7) and scientific notation (`1.2345678E7`,
//! `1.0E-4`) outside it. Rust's own formatting never picks scientific notation, so without this
//! the JSON and YAML documents differ from the reference's for very large or very small numbers.
//!
//! Known divergence: subnormals. Java's digit selection for subnormals is not shortest-round-trip
//! (it writes the minimum positive double as `4.9E-324`; this writes `5.0E-324`). Matching it
//! would mean porting the JDK's exact binary-to-decimal conversion; subnormals do not occur in
//! ontology documents, so the divergence is documented rather than fixed.

/// The `Double.toString` spelling of a finite double.
pub(crate) fn format_double(value: f64) -> String {
    if value == 0.0 {
        return if value.is_sign_negative() {
            "-0.0"
        } else {
            "0.0"
        }
        .to_owned();
    }
    // `{:e}` writes the shortest round-trip mantissa and the decimal exponent: "1.2345678e7".
    let scientific = format!("{value:e}");
    let (mantissa, exponent) = scientific.split_once('e').expect("{:e} writes an exponent");
    let exponent: i32 = exponent.parse().expect("{:e} writes a numeric exponent");
    let digits: String = mantissa.chars().filter(|c| c.is_ascii_digit()).collect();
    let negative = mantissa.starts_with('-');

    let mut out = String::new();
    if negative {
        out.push('-');
    }
    if (-3..7).contains(&exponent) {
        // Plain notation: the point after `exponent` digits, padded with zeros as needed.
        if exponent >= 0 {
            let point = exponent as usize + 1;
            if digits.len() > point {
                out.push_str(&digits[..point]);
                out.push('.');
                out.push_str(&digits[point..]);
            } else {
                out.push_str(&digits);
                out.push_str(&"0".repeat(point - digits.len()));
                out.push_str(".0");
            }
        } else {
            out.push_str("0.");
            out.push_str(&"0".repeat((-exponent - 1) as usize));
            out.push_str(&digits);
        }
    } else {
        // Scientific notation: one digit before the point, at least one after, uppercase E.
        out.push_str(&digits[..1]);
        out.push('.');
        out.push_str(if digits.len() > 1 { &digits[1..] } else { "0" });
        out.push('E');
        out.push_str(&exponent.to_string());
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matches_java_double_to_string() {
        // (value, Java's Double.toString)
        for (value, expected) in [
            (0.0, "0.0"),
            (-0.0, "-0.0"),
            (1.0, "1.0"),
            (40.0, "40.0"),
            (4.5, "4.5"),
            (-0.5, "-0.5"),
            (100.0, "100.0"),
            (0.001, "0.001"),
            (9999999.0, "9999999.0"),
            (12345678.0, "1.2345678E7"),
            (1e-4, "1.0E-4"),
            (1e-5, "1.0E-5"),
            (1.5e30, "1.5E30"),
            (-2.5e-10, "-2.5E-10"),
            (1.1, "1.1"),
        ] {
            assert_eq!(format_double(value), expected, "{value}");
        }
    }
}
