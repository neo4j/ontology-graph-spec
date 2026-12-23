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
package org.neo4j.spec.graph.model;

import java.util.List;
import java.util.regex.Pattern;

public final class Version {

    public static final String V1 = "1.0.0";

    public static final String V1_1 = "1.1.0";

    public static final String V1_2 = "1.2.0";

    public static final String V2_0 = "2.0.0";

    public static final String V3_0 = "3.0.0";

    public static final String V3_1 = "3.1.0";

    public static final String LATEST = Version.V3_1;

    private static final List<String> graphSpecVersions =
            List.of(Version.V1, Version.V1_1, Version.V1_2, Version.V2_0, Version.V3_0, Version.LATEST);

    public static final String SCHEMA_BASE = "https://neo4j.com/docs/ontology-graph-spec/";

    public static final String SCHEMA_FILE = "schema.json";

    private static final Pattern VERSION_FORMAT = Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+([-+].*)?");

    private Version() {}

    /**
     * Every released graph spec version, oldest first, ending with {@code LATEST}.
     * Check-list:
     * - Update {@code LATEST}
     * - Migration support in {@code org.neo4j.spec.graph.defaultConfig}
     * - Update consts in /go/migration/migration.go
     * - Update docs
     * - `README.md`
     * - `docs/modules/format/pages/getting-started.adoc`
     * - `docs/modules/format/pages/versioning.adoc`
     * - `docs/modules/format/pages/reference/model.adoc`
     * - `docs/modules/libraries/pages/migration.adoc`
     * - `docs/modules/ROOT/pages/upgrading-to-3.adoc`
     * - `docs/antora.yml`
     */
    public static List<String> graphSpecVersions() {
        return Version.graphSpecVersions;
    }

    public static String schemaUrl(String version) {
        return Version.SCHEMA_BASE + version + "/" + Version.SCHEMA_FILE;
    }

    public static boolean isReleasedSchemaUrl(String schema) {
        String base = trimTrailingSlashes(schema);
        if (base.endsWith(Version.SCHEMA_FILE)) {
            base = base.substring(0, base.length() - Version.SCHEMA_FILE.length());
        }
        base = trimTrailingSlashes(base);
        for (String version : Version.graphSpecVersions) {
            if ((Version.SCHEMA_BASE + version).equals(base)) {
                return true;
            }
        }
        return false;
    }

    public static String parseSchemaVersion(String schema) {
        String path = trimTrailingSlashes(schema.strip());
        if (path.endsWith(Version.SCHEMA_FILE)) {
            path = path.substring(0, path.length() - Version.SCHEMA_FILE.length());
        }
        String version = trimTrailingSlashes(path);
        version = version.substring(version.lastIndexOf('/') + 1);
        if (!VERSION_FORMAT.matcher(version).matches()) {
            throw new VersionException("Unable to determine version from schema '" + schema + "'");
        }
        return version;
    }

    private static String trimTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
