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

use serde::de::{Deserializer, Error, Visitor};
use serde::Deserialize;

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

fn parse_i64<E: Error>(value: &str) -> Result<i64, E> {
    value
        .trim()
        .parse::<i64>()
        .map_err(|_| E::custom(format!("invalid integer \"{value}\"")))
}

fn finite<E: Error>(value: f64) -> Result<f64, E> {
    if value.is_finite() {
        Ok(value)
    } else {
        Err(E::custom(format!("non-finite number {value}")))
    }
}

fn parse_f64<E: Error>(value: &str) -> Result<f64, E> {
    match value.trim().parse::<f64>() {
        Ok(number) => finite(number),
        Err(_) => Err(E::custom(format!("invalid number \"{value}\""))),
    }
}

/// Reads an integer, or a quoted integer (`dimension: "4"` reads as 4). Anything that isn't a
/// whole number is an error, as is null unless the caller allows it by taking the `Option`.
struct IntegerVisitor;

impl<'de> Visitor<'de> for IntegerVisitor {
    type Value = Option<i64>;

    fn expecting(&self, formatter: &mut std::fmt::Formatter) -> std::fmt::Result {
        formatter.write_str("an integer")
    }

    fn visit_i64<E: Error>(self, value: i64) -> Result<Option<i64>, E> {
        Ok(Some(value))
    }

    fn visit_u64<E: Error>(self, value: u64) -> Result<Option<i64>, E> {
        i64::try_from(value)
            .map(Some)
            .map_err(|_| E::custom(format!("integer {value} is out of range")))
    }

    fn visit_str<E: Error>(self, value: &str) -> Result<Option<i64>, E> {
        parse_i64(value).map(Some)
    }

    fn visit_unit<E: Error>(self) -> Result<Option<i64>, E> {
        Ok(None)
    }

    fn visit_none<E: Error>(self) -> Result<Option<i64>, E> {
        Ok(None)
    }

    fn visit_some<D2: Deserializer<'de>>(self, deserializer: D2) -> Result<Option<i64>, D2::Error> {
        deserializer.deserialize_any(IntegerVisitor)
    }
}

/// Deserializes a nullable integer that may be quoted.
pub(crate) fn option_i64_lenient<'de, D>(deserializer: D) -> Result<Option<i64>, D::Error>
where
    D: Deserializer<'de>,
{
    deserializer.deserialize_any(IntegerVisitor)
}

/// Deserializes a non-nullable integer that may be quoted.
pub(crate) fn i64_lenient<'de, D>(deserializer: D) -> Result<i64, D::Error>
where
    D: Deserializer<'de>,
{
    deserializer
        .deserialize_any(IntegerVisitor)?
        .ok_or_else(|| D::Error::custom("expected an integer, not null"))
}

/// Reads a finite number, or a quoted one (`x: "2024"` reads as 2024.0). NaN and infinity are
/// errors however they're written, as in the reference.
struct FloatVisitor;

impl<'de> Visitor<'de> for FloatVisitor {
    type Value = Option<f64>;

    fn expecting(&self, formatter: &mut std::fmt::Formatter) -> std::fmt::Result {
        formatter.write_str("a finite number")
    }

    fn visit_f64<E: Error>(self, value: f64) -> Result<Option<f64>, E> {
        finite(value).map(Some)
    }

    fn visit_i64<E: Error>(self, value: i64) -> Result<Option<f64>, E> {
        Ok(Some(value as f64))
    }

    fn visit_u64<E: Error>(self, value: u64) -> Result<Option<f64>, E> {
        Ok(Some(value as f64))
    }

    fn visit_str<E: Error>(self, value: &str) -> Result<Option<f64>, E> {
        parse_f64(value).map(Some)
    }

    fn visit_unit<E: Error>(self) -> Result<Option<f64>, E> {
        Ok(None)
    }

    fn visit_none<E: Error>(self) -> Result<Option<f64>, E> {
        Ok(None)
    }

    fn visit_some<D2: Deserializer<'de>>(self, deserializer: D2) -> Result<Option<f64>, D2::Error> {
        deserializer.deserialize_any(FloatVisitor)
    }
}

/// Deserializes a non-nullable finite number that may be quoted.
pub(crate) fn f64_lenient<'de, D>(deserializer: D) -> Result<f64, D::Error>
where
    D: Deserializer<'de>,
{
    deserializer
        .deserialize_any(FloatVisitor)?
        .ok_or_else(|| D::Error::custom("expected a number, not null"))
}

/// Deserializes a nullable finite `f32` that may be quoted.
pub(crate) fn option_f32_lenient<'de, D>(deserializer: D) -> Result<Option<f32>, D::Error>
where
    D: Deserializer<'de>,
{
    let value = deserializer.deserialize_any(FloatVisitor)?;
    Ok(value.map(|number| number as f32))
}

struct FiniteF64(f64);

impl<'de> Deserialize<'de> for FiniteF64 {
    fn deserialize<D: Deserializer<'de>>(deserializer: D) -> Result<Self, D::Error> {
        f64_lenient(deserializer).map(FiniteF64)
    }
}

/// Deserializes a list of finite numbers that may be quoted.
pub(crate) fn f64_vec_lenient<'de, D>(deserializer: D) -> Result<Vec<f64>, D::Error>
where
    D: Deserializer<'de>,
{
    let values: Vec<FiniteF64> = Vec::deserialize(deserializer)?;
    Ok(values.into_iter().map(|value| value.0).collect())
}
