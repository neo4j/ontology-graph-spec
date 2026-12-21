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
package org.neo4j.spec.graph.migrate.migration.dataModel

import org.neo4j.spec.graph.codec.schema.SchemaLiteral
import org.neo4j.spec.graph.codec.schema.SchemaMap
import org.neo4j.spec.graph.codec.schema.SchemaNull
import org.neo4j.spec.graph.codec.schema.schemaMapOf
import org.neo4j.spec.graph.codec.schema.toNotEmpty
import org.neo4j.spec.graph.migrate.Migration
import org.neo4j.spec.graph.model.NameFormat
import org.neo4j.spec.graph.model.Type
import org.neo4j.spec.graph.model.Version
import org.neo4j.spec.graph.model.type.ConstraintType
import org.neo4j.spec.graph.model.type.IndexType
import org.neo4j.spec.graph.validate.jsonPointerOf
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.iterator

/**
 * Latest Graph Spec -> Data Model 3.0.
 */
class GraphSpecDataModelV3Migration :
    Migration(
        fromType = Type.GRAPH_SPEC,
        from = Version.LATEST,
        toType = Type.DATA_MODEL,
        to = Version.DATA_MODEL_V3_0
    ) {

    override fun migrate(schema: SchemaMap): SchemaMap {
        rejectTools(schema, "extensions")
        for (kind in listOf("nodes", "relationships")) {
            for ((id, owner) in schema.mapOfMapsOrNull(kind).orEmpty()) {
                rejectTools(owner, kind, id, "extensions")
            }
        }
        val constraints = mutableListOf<SchemaMap>()
        val indexes = mutableListOf<SchemaMap>()
        val sharedIds = idsSharedAcrossOwners(schema)
        val sharedPropertyKeys = sharedPropertyKeys(schema)
        val nodeLabels = nodeLabelTokens(schema)
        val nodeData = convertNodes(schema, constraints, indexes, sharedIds, sharedPropertyKeys)
        val relData = convertRelationships(schema, constraints, indexes, sharedIds, sharedPropertyKeys)
        val vectorConfigurations = vectorIndexConfigsFromIndexOptions(indexes)
        return schemaMapOf(
            "version" to "3.0.0",
            "visualisation" toNotEmpty convertVisualisation(schema),
            "graphSchemaRepresentation" to schemaMapOf(
                "version" to "1.0.0",
                "graphSchema" to schemaMapOf(
                    "nodeLabels" to (nodeData?.labelsMap ?: emptyList()),
                    "relationshipTypes" to (relData?.typesMap ?: emptyList()),
                    "nodeObjectTypes" to (nodeData?.objectTypes ?: emptyList()),
                    "relationshipObjectTypes" to (relData?.objectTypes ?: emptyList()),
                    "constraints" to constraints,
                    "indexes" to indexes
                )
            ),
            "graphSchemaExtensionsRepresentation" to
                convertExtensions(schema, sharedPropertyKeys, nodeLabels, vectorConfigurations),
            "graphMappingRepresentation" to convertGraphMapping(schema, sharedPropertyKeys, nodeLabels),
            "configurations" to schemaMapOf("idsToIgnore" to emptyList<String>())
        )
    }

    private fun rejectTools(owner: SchemaMap, vararg path: Any) {
        val id = owner.mapOrNull("extensions")?.mapOrNull("tools")?.keys?.firstOrNull() ?: return
        throw IllegalArgumentException(
            "Tool ${jsonPointerOf(*path, "tools", id)} can't be expressed in Data Model 3.0.0, which has no tools"
        )
    }

    private fun convertGraphMapping(
        schema: SchemaMap,
        sharedPropertyKeys: Set<String>,
        nodeLabels: Map<String, String>
    ): SchemaMap {
        val relationships = schema.mapOfMapsOrNull("relationships").orEmpty()
        val mappings = schema.mapOrNull("extensions")?.mappings().orEmpty()
        val (nodeMappings, relationshipMappings) = mappings.mapNotNull { mapping ->
            require(mapping.listOrNull("identifying_columns").isNullOrEmpty()) {
                "Mapping ${mapping.path} identifies by columns, which Data Model 3.0.0 doesn't support"
            }
            when {
                mapping.containsKey("node") -> {
                    val nodeId = mapping.string("node")
                    "node" to schemaMapOf(
                        "node" to refOf(nodeId),
                        "tableName" to mapping.literal("table"),
                        "propertyMappings" to
                            convertPropertyMappings(
                                mapping.mapOfMapsOrNull("properties"),
                                nodePropertyPrefix(nodeId, nodeLabels),
                                sharedPropertyKeys
                            ),
                        MAPPING_FILTER to fileFilter(mapping)
                    )
                }
                mapping.containsKey("relationship") -> {
                    val relId = findRelationshipId(relationships, mapping) ?: return@mapNotNull null
                    val relationship = relationships.getValue(relId)
                    "rel" to schemaMapOf(
                        "relationship" to refOf(relId),
                        "tableName" to mapping.literal("table"),
                        "fromMappings" toNotEmpty
                            convertIdentifiers(
                                mapping.listOfMapsOrNull("from_node_identifier"),
                                nodePropertyPrefix(relationship.mapOrNull("from")?.stringOrNull("node"), nodeLabels),
                                sharedPropertyKeys
                            ),
                        "toMappings" toNotEmpty
                            convertIdentifiers(
                                mapping.listOfMapsOrNull("to_node_identifier"),
                                nodePropertyPrefix(relationship.mapOrNull("to")?.stringOrNull("node"), nodeLabels),
                                sharedPropertyKeys
                            ),
                        "propertyMappings" to
                            convertPropertyMappings(
                                mapping.mapOfMapsOrNull("properties"),
                                ownerPrefix("relationshipType", relId),
                                sharedPropertyKeys
                            ),
                        MAPPING_FILTER to fileFilter(mapping)
                    )
                }
                else -> error("Invalid mapping type, must be node or relationship.")
            }
        }.partition { it.first == "node" }
        return schemaMapOf(
            "dataSourceSchema" to
                convertSourceSchema(schema.mapOrNull("extensions")?.mapOfMapsOrNull("data_source_tables")),
            "nodeMappings" to nodeMappings.map { it.second },
            "relationshipMappings" to relationshipMappings.map { it.second }
        )
    }

    /**
     * The file filter kept as custom data on a mapping, if any.
     */
    private fun fileFilter(mapping: SchemaMap): SchemaMap? = mapping.mapOrNull("custom")?.mapOrNull(FILE_FILTER)

    internal fun convertExtensions(
        schema: SchemaMap,
        sharedPropertyKeys: Set<String> = emptySet(),
        nodeLabels: Map<String, String> = emptyMap(),
        vectorIndexConfigurations: List<SchemaMap>
    ): SchemaMap = schemaMapOf(
        "nodeKeyProperties" to
            convertMappingKeyProperties(schema, "node", sharedPropertyKeys, nodeLabels),
        "relationshipKeyProperties" toNotEmpty
            convertMappingKeyProperties(schema, "relationship", sharedPropertyKeys, nodeLabels),
        "vectorIndexConfigurations" toNotEmpty vectorIndexConfigurations
    )

    internal fun vectorIndexConfigsFromIndexOptions(indexes: List<SchemaMap>): List<SchemaMap> =
        indexes.filter { it.stringOrNull("indexType")?.lowercase() == "vector" }.mapNotNull { index ->
            val options = index.mapOrNull("options") ?: return@mapNotNull null
            val config = graphSpecOptionByVectorIndexConfigKey.entries.mapNotNull { (dataModelKey, graphSpecKey) ->
                options.literalOrNull(graphSpecKey)?.let { dataModelKey to it }
            }
            if (config.isEmpty()) {
                return@mapNotNull null
            }
            for (graphSpecKey in graphSpecOptionByVectorIndexConfigKey.values) {
                options.remove(graphSpecKey)
            }
            schemaMapOf("index" to refOf(index.id()), *config.toTypedArray())
        }

    internal fun convertMappingKeyProperties(
        schema: SchemaMap,
        singular: String,
        sharedPropertyKeys: Set<String> = emptySet(),
        nodeLabels: Map<String, String> = emptyMap()
    ): List<SchemaMap> {
        val keyProperties = mutableMapOf<String, MutableSet<String>>()
        for (mapping in schema.mapOrNull("extensions")?.mappings().orEmpty()) {
            val entity = mapping.stringOrNull(singular) ?: continue
            val keys = mapping.listOrNull("identifying_properties") ?: continue
            if (keys.isNotEmpty()) {
                val set = keyProperties.getOrPut(entity) { mutableSetOf() }
                set.addAll(keys.map { id -> (id as SchemaLiteral).string })
            }
        }
        return keyProperties.map { (entity, keys) ->
            val propertyPrefix = if (singular == "node") {
                nodePropertyPrefix(entity, nodeLabels)
            } else {
                ownerPrefix("relationshipType", entity)
            }
            schemaMapOf(
                singular to refOf(entity),
                "keyProperties" to keys.map { refOf(propertyId(propertyPrefix, it, sharedPropertyKeys)) }
            )
        }
    }

    /**
     * Finds the relationship ObjectType reference of a mapping, if the relationship exists
     */
    private fun findRelationshipId(relationships: Map<String, SchemaMap>, mapping: SchemaMap): String? {
        val id = mapping.string("relationship")
        return id.takeIf { relationships.containsKey(it) }
    }

    private data class RelationshipData(
        val typesMap: List<SchemaMap>,
        val objectTypes: List<SchemaMap>,
        val constraints: List<SchemaMap>,
        val indexes: List<SchemaMap>
    )

    private fun convertRelationships(
        schema: SchemaMap,
        constraints: MutableList<SchemaMap>,
        indexes: MutableList<SchemaMap>,
        sharedIds: Set<String>,
        sharedPropertyKeys: Set<String>
    ): RelationshipData? {
        val relationships = schema.mapOfMapsOrNull("relationships") ?: return null
        val relationTypes = mutableListOf<SchemaMap>()
        val relationshipObjectTypes = mutableListOf<SchemaMap>()
        for ((relId, rel) in relationships) {
            val typeToken = rel.string("type")
            // FIXME if we look-up existing tokens then all relationships get combined
            //      if do don't then joint relationships always get separated
            val typeId = "rt:${relationTypes.size}"
            relationTypes.add(
                schemaMapOf(
                    "\$id" to typeId,
                    "token" to typeToken,
                    "properties" to
                        convertProperties(
                            rel.mapOfMapsOrNull("properties"),
                            ownerPrefix("relationshipType", relId),
                            sharedPropertyKeys
                        )
                )
            )

            relationshipObjectTypes.add(
                schemaMapOf(
                    "\$id" to relId,
                    "type" to refOf(typeId),
                    "from" to convertTarget(rel.map("from")),
                    "to" to convertTarget(rel.map("to")),
                    "description" to rel.literalOrNull("description"),
                    "aliases" toNotEmpty rel.listOrNull("aliases"),
                    "reference" to rel.literalOrNull("reference")?.takeUnless { it.string.isEmpty() }
                )
            )

            constraints.addAll(
                convertElements(
                    elements = rel.mapOfMapsOrNull("constraints"),
                    entityType = "relationship",
                    refId = typeId,
                    ownerId = relId,
                    sharedIds = sharedIds,
                    propertyOwnerPrefix = ownerPrefix("relationshipType", relId),
                    sharedPropertyKeys = sharedPropertyKeys,
                    typeKey = "constraintType",
                    typeTransform = ::constraintType,
                    generatedName = { element, ids -> element.constraintName(ids, typeToken) }
                )
            )
            indexes.addAll(
                convertElements(
                    elements = rel.mapOrNull("extensions")?.mapOfMapsOrNull("indexes"),
                    entityType = "relationship",
                    refId = typeId,
                    ownerId = relId,
                    sharedIds = sharedIds,
                    propertyOwnerPrefix = ownerPrefix("relationshipType", relId),
                    sharedPropertyKeys = sharedPropertyKeys,
                    typeKey = "indexType",
                    typeTransform = ::indexType,
                    generatedName = { element, ids -> element.indexName(ids, typeToken) }
                )
            )
        }
        return RelationshipData(
            typesMap = relationTypes,
            objectTypes = relationshipObjectTypes,
            constraints = constraints,
            indexes = indexes
        )
    }

    private data class NodeData(
        val labelsMap: List<Map<String, Any?>>,
        val objectTypes: List<SchemaMap>,
        val constraints: List<SchemaMap>,
        val indexes: List<SchemaMap>
    )

    private fun convertNodes(
        schema: SchemaMap,
        constraints: MutableList<SchemaMap>,
        indexes: MutableList<SchemaMap>,
        sharedIds: Set<String>,
        sharedPropertyKeys: Set<String>
    ): NodeData? {
        val nodes = schema.mapOfMapsOrNull("nodes") ?: return null
        val nodeLabelsMap = mutableMapOf<String, String>()
        val nodeLabels = mutableListOf<SchemaMap>()
        val nodeObjectTypes = mutableListOf<SchemaMap>()
        // A label's properties come from the node it identifies; labels only implied or optional have none
        val identifierProperties = mutableMapOf<String, Map<String, SchemaMap>?>()
        for (node in nodes.values) {
            val identifier = node.mapOrNull("labels")?.stringOrNull("identifier") ?: continue
            if (identifier !in identifierProperties) {
                identifierProperties[identifier] = node.mapOfMapsOrNull("properties")
            }
        }
        for ((nodeId, node) in nodes) {
            val labelsInfo = node.mapOrNull("labels")
            val primaryLabel = labelsInfo?.stringOrNull("identifier")
                ?: error("Node at ${node.path} has no label, set label or labels.identifier")
            val impliedLabels = labelsInfo.listOrNull("implied")?.map { it.toString() } ?: emptyList()
            val optionalLabels = labelsInfo.listOrNull("optional")?.map { it.toString() } ?: emptyList()

            var primaryLabelId = "nl:null"

            // Implied and optional labels are refs to the same label entries as identifier labels
            fun labelRefFor(label: String): SchemaMap {
                var labelId = nodeLabelsMap[label]
                if (labelId == null) {
                    labelId = "nl:${nodeLabels.size}"
                    nodeLabelsMap[label] = labelId
                    nodeLabels.add(
                        schemaMapOf(
                            "\$id" to labelId,
                            "token" to label,
                            "properties" to
                                convertProperties(
                                    identifierProperties[label],
                                    ownerPrefix("nodeLabel", label),
                                    sharedPropertyKeys
                                )
                        )
                    )
                }
                if (label == primaryLabel) {
                    primaryLabelId = labelId
                }
                return refOf(labelId)
            }
            val labelRefs = listOf(labelRefFor(primaryLabel))
            val impliedLabelRefs = impliedLabels.map(::labelRefFor)
            val optionalLabelRefs = optionalLabels.map(::labelRefFor)
            nodeObjectTypes.add(
                schemaMapOf(
                    "\$id" to nodeId,
                    "labels" to labelRefs,
                    "impliedLabels" toNotEmpty impliedLabelRefs,
                    "optionalLabels" toNotEmpty optionalLabelRefs,
                    "description" to node.literalOrNull("description"),
                    "aliases" toNotEmpty node.listOrNull("aliases"),
                    "reference" to node.literalOrNull("reference")?.takeUnless { it.string.isEmpty() }
                )
            )
            constraints.addAll(
                convertElements(
                    elements = node.mapOfMapsOrNull("constraints"),
                    entityType = "node",
                    refId = primaryLabelId,
                    ownerId = nodeId,
                    sharedIds = sharedIds,
                    propertyOwnerPrefix = ownerPrefix("nodeLabel", primaryLabel),
                    sharedPropertyKeys = sharedPropertyKeys,
                    typeKey = "constraintType",
                    typeTransform = ::constraintType,
                    generatedName = { element, ids -> element.constraintName(ids, primaryLabel) }
                )
            )
            indexes.addAll(
                convertElements(
                    elements = node.mapOrNull("extensions")?.mapOfMapsOrNull("indexes"),
                    entityType = "node",
                    refId = primaryLabelId,
                    ownerId = nodeId,
                    sharedIds = sharedIds,
                    propertyOwnerPrefix = ownerPrefix("nodeLabel", primaryLabel),
                    sharedPropertyKeys = sharedPropertyKeys,
                    typeKey = "indexType",
                    typeTransform = ::indexType,
                    generatedName = { element, ids -> element.indexName(ids, primaryLabel) }
                )
            )
        }
        return NodeData(nodeLabels, nodeObjectTypes, constraints, indexes)
    }

    /**
     * Mappings are grouped by id, the data model has no such grouping so they're flattened into a single list.
     */
    private fun SchemaMap.mappings(): List<SchemaMap> =
        mapOfListsOfMapsOrNull("data_source_mappings").orEmpty().values.flatten()

    private fun convertSourceSchema(tables: Map<String, SchemaMap>?): SchemaMap {
        if (tables == null) {
            return schemaMapOf(
                "type" to SchemaNull(),
                "tableSchemas" to emptyList<SchemaMap>()
            )
        }
        val tableSchemas = mutableListOf<SchemaMap>()
        var sourceType: Any? = null
        for ((tableName, table) in tables) {
            if (sourceType == null) {
                sourceType = table.literalOrNull("source")
            }
            tableSchemas.add(
                schemaMapOf(
                    "name" to tableName,
                    "expanded" to true,
                    "fields" to convertFields(table.listOfMapsOrNull("columns")),
                    "primaryKeys" to table.listOrNull("primary_keys"),
                    "foreignKeys" to convertForeignKeys(table.mapOfMapsOrNull("foreign_keys"))
                )
            )
        }
        return schemaMapOf(
            "type" to (sourceType ?: SchemaNull()),
            "tableSchemas" to tableSchemas
        )
    }

    internal fun convertVisualisation(schema: SchemaMap): SchemaMap {
        val nodes = schema.mapOfMapsOrNull("nodes").orEmpty()
        return schemaMapOf(
            "nodes" toNotEmpty nodes.mapNotNull { (id, node) ->
                val pos = node.mapOrNull("extensions")?.mapOrNull("display") ?: return@mapNotNull null
                schemaMapOf(
                    "id" to id,
                    "position" to schemaMapOf(
                        "x" to pos.literal("x"),
                        "y" to pos.literal("y")
                    )
                )
            }
        )
    }

    /**
     * A relationship end as a reference to its node, with any cardinality.
     */
    private fun convertTarget(target: SchemaMap): SchemaMap = schemaMapOf(
        "\$ref" to "#${target.string("node").removePrefix("#")}",
        "count" to target.literalOrNull("count"),
        "minCount" to target.literalOrNull("min_count"),
        "maxCount" to target.literalOrNull("max_count")
    )

    internal fun convertProperties(
        properties: Map<String, SchemaMap>?,
        propertyOwnerPrefix: String = "",
        sharedPropertyKeys: Set<String> = emptySet()
    ): List<SchemaMap> {
        if (properties.isNullOrEmpty()) {
            return emptyList()
        }
        return properties.map { (propId, prop) ->
            schemaMapOf(
                "\$id" to propertyId(propertyOwnerPrefix, propId, sharedPropertyKeys),
                "token" to propId,
                "type" to entityPropertyType(prop.stringOrNull("type"), prop.intOrNull("dimension")),
                "nullable" to false,
                "description" to prop.literalOrNull("description"),
                "aliases" toNotEmpty prop.listOrNull("aliases"),
                "reference" to prop.literalOrNull("reference")?.takeUnless { it.string.isEmpty() },
                "pattern" to prop.literalOrNull("pattern")?.takeUnless { it.string.isEmpty() },
                "one_of" toNotEmpty prop.listOrNull("one_of")
            )
        }
    }

    /**
     * Property keys shared by more than one label or relationship type need owner-scoped data model ids, as the
     * data model references properties by id across the whole document.
     */
    private fun sharedPropertyKeys(schema: SchemaMap): Set<String> {
        val owners = mutableListOf<Set<String>>()
        val labelProperties = linkedMapOf<String, Set<String>>()
        for (node in schema.mapOfMapsOrNull("nodes").orEmpty().values) {
            val label = node.mapOrNull("labels")?.stringOrNull("identifier") ?: continue
            labelProperties.getOrPut(label) { node.mapOfMapsOrNull("properties").orEmpty().keys }
        }
        owners.addAll(labelProperties.values)
        for (relationship in schema.mapOfMapsOrNull("relationships").orEmpty().values) {
            owners.add(relationship.mapOfMapsOrNull("properties").orEmpty().keys)
        }
        return owners.flatten().groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    }

    private fun nodeLabelTokens(schema: SchemaMap): Map<String, String> =
        schema.mapOfMapsOrNull("nodes").orEmpty().mapNotNull { (nodeId, node) ->
            node.mapOrNull("labels")?.stringOrNull("identifier")?.let { nodeId to it }
        }.toMap()

    private fun nodePropertyPrefix(nodeId: String?, nodeLabels: Map<String, String>): String =
        ownerPrefix("nodeLabel", nodeLabels[nodeId] ?: nodeId.orEmpty())

    private fun propertyId(propertyOwnerPrefix: String, key: String, sharedPropertyKeys: Set<String>): String =
        if (key in sharedPropertyKeys) propertyOwnerPrefix + key else key

    internal fun idsSharedAcrossOwners(schema: SchemaMap): Set<String> {
        val owners = schema.mapOfMapsOrNull("nodes").orEmpty().values +
            schema.mapOfMapsOrNull("relationships").orEmpty().values
        return owners.flatMap { owner ->
            (
                owner.mapOfMapsOrNull("constraints").orEmpty().keys +
                    owner.mapOrNull("extensions")?.mapOfMapsOrNull("indexes").orEmpty().keys
                ).distinct()
        }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    }

    internal fun convertElements(
        elements: Map<String, SchemaMap>?,
        entityType: String,
        refId: String,
        ownerId: String,
        sharedIds: Set<String>,
        propertyOwnerPrefix: String,
        sharedPropertyKeys: Set<String>,
        typeKey: String,
        typeTransform: (String) -> String,
        generatedName: (element: SchemaMap, propertyIds: List<String>) -> String
    ): List<SchemaMap> {
        if (elements.isNullOrEmpty()) {
            return emptyList()
        }
        return elements.map { (name, element) ->
            val propertyIds = element.listOrNull("properties")?.map { propId ->
                (propId as SchemaLiteral).string
            } ?: emptyList()
            val type = typeTransform(element.string("type"))
            schemaMapOf(
                "\$id" to if (name in sharedIds) ownerPrefix(entityType, ownerId) + name else name,
                "name" to element.resolvedName(propertyIds) { generatedName(element, propertyIds) },
                typeKey to type,
                "entityType" to entityType,
                "nodeLabel" to if (entityType == "node") refOf(refId) else null,
                "properties" to propertyIds.map {
                    refOf(propertyId(propertyOwnerPrefix, it, sharedPropertyKeys))
                },
                "relationshipType" to if (entityType == "relationship") refOf(refId) else null,
                "options" toNotEmpty element.mapOrNull("options")
            )
        }
    }

    private fun SchemaMap.resolvedName(propertyIds: List<String>, generate: () -> String): String {
        stringOrNull("name")?.takeUnless { it.isBlank() }?.let { return it }
        if (propertyIds.isEmpty()) {
            return ""
        }
        return generate()
    }

    private fun SchemaMap.constraintName(propertyIds: List<String>, entityToken: String): String {
        val typeName = string("type")
        val type = ConstraintType.entries.find { it.name == typeName }
            ?: error("Unknown constraint type: '$typeName' at $path.type")
        return NameFormat.constraintName(propertyIds, entityToken, type)
    }

    private fun SchemaMap.indexName(propertyIds: List<String>, entityToken: String): String {
        val typeName = string("type")
        val type = IndexType.entries.find { it.name == typeName }
            ?: error("Unknown index type: '$typeName' at $path.type")
        return NameFormat.indexName(propertyIds, entityToken, type)
    }

    internal fun convertFields(fields: List<SchemaMap>?): List<SchemaMap> {
        if (fields.isNullOrEmpty()) {
            return emptyList()
        }
        return fields.map { field ->
            schemaMapOf(
                "name" to field.literalOrNull("name"),
                "rawType" to field.literalOrNull("type"),
                "size" to field.literalOrNull("size"),
                "recommendedType" to field.literalOrNull("suggested")?.let {
                    propertyType(it.string, field.intOrNull("dimension"))
                },
                "supportedTypes" to field.listOrNull("supported")?.map {
                    propertyType((it as SchemaLiteral).string, field.intOrNull("dimension"))
                }?.distinct(),
                "sample" to field.mapOrNull("custom")?.literalOrNull("sample")
            )
        }
    }

    internal fun convertForeignKeys(foreignKeys: Map<String, SchemaMap>?): List<SchemaMap> {
        if (foreignKeys.isNullOrEmpty()) {
            return emptyList()
        }
        return foreignKeys.values.map { fk ->
            val columns = fk.list("columns").map { it.toString() }
            val references = fk.map("references")
            val referencedColumns = references.list("columns").map { it.toString() }

            val fieldMaps = columns.indices.map { i ->
                schemaMapOf(
                    "field" to columns[i],
                    "referencedField" to (referencedColumns.getOrNull(i) ?: referencedColumns.last())
                    // TODO set or list with duplicates?
                )
            }

            schemaMapOf(
                "referencedTable" to references.literal("table"),
                "fields" to fieldMaps
            )
        }
    }

    internal fun convertPropertyMappings(
        properties: Map<String, SchemaMap>?,
        propertyOwnerPrefix: String = "",
        sharedPropertyKeys: Set<String> = emptySet()
    ): List<SchemaMap> {
        if (properties.isNullOrEmpty()) {
            return emptyList()
        }
        return properties.map { (propId, propDef) ->
            schemaMapOf(
                "fieldName" to propDef.literal("column"),
                "property" to refOf(propertyId(propertyOwnerPrefix, propId, sharedPropertyKeys))
            )
        }
    }

    private fun convertIdentifiers(
        identifiers: List<SchemaMap>?,
        propertyOwnerPrefix: String,
        sharedPropertyKeys: Set<String>
    ): Map<String, Any> = identifiers.orEmpty().associate { identifier ->
        require(identifier.stringOrNull("node_column") == null) {
            "Identifier ${identifier.path} identifies by a node column, which Data Model 3.0.0 doesn't support"
        }
        val property = identifier.string("node_property")
        "#${propertyId(propertyOwnerPrefix, property, sharedPropertyKeys)}" to identifier.literal("relationship_column")
    }

    companion object {
        private const val FILE_FILTER = DataModelV3GraphSpecMigration.FILE_FILTER
        private const val MAPPING_FILTER = DataModelV3GraphSpecMigration.MAPPING_FILTER

        private fun type(string: String?): String? = when (string?.uppercase()) {
            "LOCAL DATETIME" -> "localdatetime"
            "ZONED DATETIME" -> "datetime"
            "STRING" -> "string"
            "INTEGER" -> "integer"
            "FLOAT" -> "float"
            "DATE" -> "date"
            "BOOLEAN" -> "boolean"
            "ANY" -> null
            "LOCAL TIME" -> "localtime"
            "ZONED TIME" -> "time"
            "POINT" -> "point"
            else -> string?.lowercase()
        }

        private fun propertyType(propertyType: String?, dimension: Int? = null) = when {
            propertyType == "ANY" -> SchemaNull()
            propertyType != null && propertyType.startsWith("VECTOR") -> schemaMapOf(
                "type" to "vector",
                "items" to schemaMapOf("type" to type(propertyType.removePrefix("VECTOR<").removeSuffix(">"))),
                "dimension" to dimension
            )
            propertyType != null && propertyType.startsWith("LIST") -> schemaMapOf(
                "type" to "array",
                "items" to schemaMapOf("type" to scalarType(propertyType.removePrefix("LIST<").removeSuffix(">")))
            )
            else -> schemaMapOf("type" to scalarType(propertyType))
        }

        /**
         * Node and relationship properties keep `ANY` (also an omitted type) and `UUID`, which the data model has as
         * standalone types. Table columns still use [propertyType], as Data Importer can't use them.
         */
        private fun entityPropertyType(propertyType: String?, dimension: Int?) = when (propertyType) {
            null, "ANY" -> schemaMapOf("type" to "any")
            "UUID" -> schemaMapOf("type" to "uuid")
            else -> propertyType(propertyType, dimension)
        }

        /**
         * Some scalar types are not supported in data model. To ensure the data model output is still valid,
         * map them to the closest data model type.
         */
        private fun scalarType(string: String?): String? = when (string?.uppercase()) {
            "FLOAT32" -> "float"
            "INTEGER8", "INTEGER16", "INTEGER32" -> "integer"
            "UUID" -> "string"
            else -> type(string)
        }

        private fun constraintType(name: String): String = when (name) {
            "UNIQUE" -> "uniqueness"
            "EXISTS" -> "propertyExistence"
            "PROPERTY_TYPE" -> "propertyType"
            "KEY" -> "key"
            else -> name.lowercase()
        }

        private fun indexType(name: String): String = when (name) {
            "LOOKUP" -> "lookup"
            "RANGE" -> "range"
            "FULLTEXT" -> "fullText"
            "POINT" -> "point"
            "TEXT" -> "text"
            "VECTOR" -> "vector"
            else -> name.lowercase()
        }
    }
}
