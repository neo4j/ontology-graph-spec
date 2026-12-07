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

//! Deserialization helpers matching the reference's leniency.

use serde::de::{Error, Visitor};

/// Deserializes a non-nullable string the way the reference's lenient decoding does: numbers and
/// booleans coerce to their text (`column: 2024` reads as "2024"), an explicit null (`~`, `null`,
/// an empty value) is an error rather than the text "~" or "null".
pub(crate) fn string_lenient<'de, D>(deserializer: D) -> Result<String, D::Error>
where
    D: serde::Deserializer<'de>,
{
    struct LenientString;

    impl<'de> Visitor<'de> for LenientString {
        type Value = String;

        fn expecting(&self, formatter: &mut std::fmt::Formatter) -> std::fmt::Result {
            formatter.write_str("a string")
        }

        fn visit_str<E: Error>(self, value: &str) -> Result<String, E> {
            Ok(value.to_owned())
        }

        fn visit_string<E: Error>(self, value: String) -> Result<String, E> {
            Ok(value)
        }

        fn visit_i64<E: Error>(self, value: i64) -> Result<String, E> {
            Ok(value.to_string())
        }

        fn visit_u64<E: Error>(self, value: u64) -> Result<String, E> {
            Ok(value.to_string())
        }

        fn visit_f64<E: Error>(self, value: f64) -> Result<String, E> {
            // The reference keeps the scalar's original spelling ("1.0", "1e3"); serde hands us
            // the parsed number, so the common case is approximated: integral values get a
            // decimal point, the rest the shortest spelling.
            if value.is_finite() && value == value.trunc() && value.abs() < 1e16 {
                Ok(format!("{value:.1}"))
            } else {
                Ok(value.to_string())
            }
        }

        fn visit_bool<E: Error>(self, value: bool) -> Result<String, E> {
            Ok(value.to_string())
        }

        fn visit_unit<E: Error>(self) -> Result<String, E> {
            Err(E::custom("expected a string, not null"))
        }

        fn visit_none<E: Error>(self) -> Result<String, E> {
            Err(E::custom("expected a string, not null"))
        }

        fn visit_some<D2: serde::Deserializer<'de>>(
            self,
            deserializer: D2,
        ) -> Result<String, D2::Error> {
            deserializer.deserialize_any(LenientString)
        }
    }

    deserializer.deserialize_any(LenientString)
}

/// [`string_lenient`] for each element of a list of strings (`one_of: [2024, true]`).
pub(crate) fn strings_lenient<'de, D>(deserializer: D) -> Result<Vec<String>, D::Error>
where
    D: serde::Deserializer<'de>,
{
    #[derive(serde::Deserialize)]
    struct Lenient(#[serde(deserialize_with = "string_lenient")] String);

    let values: Vec<Lenient> = serde::Deserialize::deserialize(deserializer)?;
    Ok(values.into_iter().map(|Lenient(value)| value).collect())
}
