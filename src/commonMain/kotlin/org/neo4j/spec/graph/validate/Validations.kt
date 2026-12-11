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
package org.neo4j.spec.graph.validate

import org.neo4j.spec.graph.validate.length.StringLength
import org.neo4j.spec.graph.validate.mapping.MappingColumns
import org.neo4j.spec.graph.validate.mapping.MappingDependencies
import org.neo4j.spec.graph.validate.mapping.MappingIdentification
import org.neo4j.spec.graph.validate.mapping.MappingIdentifyingConsistency
import org.neo4j.spec.graph.validate.mapping.MappingNodeIdentifier
import org.neo4j.spec.graph.validate.mapping.NodeMappingReferences
import org.neo4j.spec.graph.validate.mapping.QueryMappingReferences
import org.neo4j.spec.graph.validate.mapping.RelationshipMappingReferences
import org.neo4j.spec.graph.validate.node.NodeAliasDuplicate
import org.neo4j.spec.graph.validate.node.NodeConstraintCoverage
import org.neo4j.spec.graph.validate.node.NodeConstraints
import org.neo4j.spec.graph.validate.node.NodeIndexLabelDuplicate
import org.neo4j.spec.graph.validate.node.NodeIndexOptions
import org.neo4j.spec.graph.validate.node.NodeIndexProperties
import org.neo4j.spec.graph.validate.node.NodeIndexPropertyDuplicate
import org.neo4j.spec.graph.validate.node.NodeIndexesExists
import org.neo4j.spec.graph.validate.node.NodeLabel
import org.neo4j.spec.graph.validate.node.NodeLabelDuplicate
import org.neo4j.spec.graph.validate.node.NodeLabelToken
import org.neo4j.spec.graph.validate.node.NodeMappingKey
import org.neo4j.spec.graph.validate.node.NodeMappingKeyDuplicate
import org.neo4j.spec.graph.validate.node.NodeMappingKeyType
import org.neo4j.spec.graph.validate.node.NodeProperties
import org.neo4j.spec.graph.validate.node.NodePropertyAliasDuplicate
import org.neo4j.spec.graph.validate.node.NodePropertyEmptyName
import org.neo4j.spec.graph.validate.node.NodePropertyPatternOneOf
import org.neo4j.spec.graph.validate.node.constraint.NodeCompositeConstraintPropertyType
import org.neo4j.spec.graph.validate.node.constraint.NodeConstraintDuplicatePropertySet
import org.neo4j.spec.graph.validate.node.constraint.NodeConstraintProperties
import org.neo4j.spec.graph.validate.node.constraint.NodeConstraintPropertyDuplicate
import org.neo4j.spec.graph.validate.node.constraint.NodeExistenceCompositeConflict
import org.neo4j.spec.graph.validate.node.constraint.NodeExistenceConstraint
import org.neo4j.spec.graph.validate.node.constraint.NodeKeyOverlap
import org.neo4j.spec.graph.validate.node.constraint.NodeTypeConstraint
import org.neo4j.spec.graph.validate.relationship.RelationshipAliasDuplicate
import org.neo4j.spec.graph.validate.relationship.RelationshipConstraints
import org.neo4j.spec.graph.validate.relationship.RelationshipEndpointColumnType
import org.neo4j.spec.graph.validate.relationship.RelationshipEndpointMapping
import org.neo4j.spec.graph.validate.relationship.RelationshipIndexOptions
import org.neo4j.spec.graph.validate.relationship.RelationshipIndexProperties
import org.neo4j.spec.graph.validate.relationship.RelationshipIndexPropertyDuplicate
import org.neo4j.spec.graph.validate.relationship.RelationshipIndexes
import org.neo4j.spec.graph.validate.relationship.RelationshipMappingKey
import org.neo4j.spec.graph.validate.relationship.RelationshipMappingKeyDuplicate
import org.neo4j.spec.graph.validate.relationship.RelationshipNodes
import org.neo4j.spec.graph.validate.relationship.RelationshipPropertyAliasDuplicate
import org.neo4j.spec.graph.validate.relationship.RelationshipPropertyEmptyName
import org.neo4j.spec.graph.validate.relationship.RelationshipPropertyPatternOneOf
import org.neo4j.spec.graph.validate.relationship.RelationshipTargetCount
import org.neo4j.spec.graph.validate.relationship.RelationshipTargetNodes
import org.neo4j.spec.graph.validate.relationship.RelationshipType
import org.neo4j.spec.graph.validate.relationship.RelationshipTypeToken
import org.neo4j.spec.graph.validate.relationship.constraint.RelationshipConstraintDuplicatePropertySet
import org.neo4j.spec.graph.validate.relationship.constraint.RelationshipConstraintPropertyDuplicate
import org.neo4j.spec.graph.validate.relationship.constraint.RelationshipExistenceConstraint
import org.neo4j.spec.graph.validate.relationship.constraint.RelationshipKeyOverlap
import org.neo4j.spec.graph.validate.relationship.constraint.RelationshipTypeConstraint
import org.neo4j.spec.graph.validate.table.TableColumnDuplicateName
import org.neo4j.spec.graph.validate.table.TableColumnEmptyName
import org.neo4j.spec.graph.validate.table.TableColumnSupportedDuplicate
import org.neo4j.spec.graph.validate.table.TableColumnType
import org.neo4j.spec.graph.validate.tool.ToolIdFormat
import kotlin.js.JsExport
import kotlin.js.JsStatic
import kotlin.jvm.JvmStatic

@JsExport
class Validations {
    companion object {
        // The rules a model must follow beyond its JSON Schema to be valid: the schema url is a released one, references resolve, constraint and
        // index details are consistent, relationship counts make sense, text is within length limits and lists such as
        // aliases, labels and index and constraint properties don't repeat an entry.
        @JsStatic
        @JvmStatic
        val core: List<Validation> = listOf(
            SchemaUrl,
            NodeTypeConstraint,
            RelationshipTypeConstraint,
            NodeConstraints,
            RelationshipConstraints,
            NodeIndexesExists,
            NodeIndexOptions,
            RelationshipIndexes,
            RelationshipIndexOptions,
            NodeExistenceConstraint,
            RelationshipExistenceConstraint,
            RelationshipNodes,
            RelationshipTargetCount,
            NodePropertyPatternOneOf,
            RelationshipPropertyPatternOneOf,
            StringLength,
            NodeAliasDuplicate,
            RelationshipAliasDuplicate,
            NodePropertyAliasDuplicate,
            RelationshipPropertyAliasDuplicate,
            NodeLabelDuplicate,
            NodeIndexLabelDuplicate,
            NodeIndexPropertyDuplicate,
            RelationshipIndexPropertyDuplicate,
            NodeConstraintPropertyDuplicate,
            RelationshipConstraintPropertyDuplicate,
            ToolIdFormat
        )

        // Every node has an identifier label and every relationship a type and from and to nodes.
        @JsStatic
        @JvmStatic
        val labelled: List<Validation> = listOf(
            NodeLabel,
            RelationshipType,
            RelationshipTargetNodes
        )

        // Property names are set, indexes and constraints have properties, constraints aren't duplicated, composite
        // constraints don't overlap an existence constraint, and index and constraint names are unique.
        @JsStatic
        @JvmStatic
        val consistentSchema: List<Validation> = listOf(
            NodePropertyEmptyName,
            RelationshipPropertyEmptyName,
            NodeIndexProperties,
            RelationshipIndexProperties,
            NodeConstraintProperties,
            NodeConstraintDuplicatePropertySet,
            RelationshipConstraintDuplicatePropertySet,
            NodeExistenceCompositeConflict,
            IndexOrConstraintNameConflict
        )

        // Node mappings have identifying properties or columns and no repeats, node mapping keys are properties of the
        // mapped node, relationship mapping keys are properties of the mapped relationship, each node identifier sets
        // exactly one of node_property and node_column and names a property of the end node, all mappings use only one
        // of properties and columns, every mapping of a node or relationship has the same identifying fields, every
        // mapping refers to a node, relationship and table that exist and to properties of the mapped node or
        // relationship, relationship mappings identify both end nodes by one of their keys with compatible column types,
        // identifying and node identifier columns are in their tables, mapping ids are unique and dependencies resolve
        // without cycles, and data source table columns have a unique name and supported type, and a type outside local
        // tables.
        @JsStatic
        @JvmStatic
        val mappable: List<Validation> = listOf(
            NodeMappingKey,
            NodeMappingKeyDuplicate,
            MappingDependencies,
            NodeMappingReferences,
            RelationshipMappingReferences,
            QueryMappingReferences,
            RelationshipMappingKey,
            RelationshipMappingKeyDuplicate,
            MappingNodeIdentifier,
            RelationshipEndpointMapping,
            RelationshipEndpointColumnType,
            MappingColumns,
            MappingIdentification,
            MappingIdentifyingConsistency,
            TableColumnEmptyName,
            TableColumnDuplicateName,
            TableColumnSupportedDuplicate,
            TableColumnType
        )

        // Neo4j bulk import restrictions: labels and types don't contain invalid characters and node mapping keys and
        // composite constraint properties must be valid types.
        @JsStatic
        @JvmStatic
        val bulkImportable: List<Validation> = listOf(
            NodeLabelToken,
            RelationshipTypeToken,
            NodeMappingKeyType,
            NodeCompositeConstraintPropertyType
        )

        // Opinionated checks the format doesn't require: every node has properties and a constraint, and no UNIQUE
        // or EXISTS constraint repeats the properties of a KEY constraint.
        @JsStatic
        @JvmStatic
        val wellConstrained: List<Validation> = listOf(
            NodeProperties,
            NodeConstraintCoverage,
            NodeKeyOverlap,
            RelationshipKeyOverlap
        )

        // Every built-in validator.
        @JsStatic
        @JvmStatic
        val all: List<Validation> =
            (core + labelled + consistentSchema + mappable + bulkImportable + wellConstrained).distinct()
    }
}
