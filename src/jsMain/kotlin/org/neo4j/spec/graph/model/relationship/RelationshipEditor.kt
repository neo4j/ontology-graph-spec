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
package org.neo4j.spec.graph.model.relationship

import js.objects.Record
import org.neo4j.spec.graph.model.GraphModelJs
import org.neo4j.spec.graph.model.addUnique
import org.neo4j.spec.graph.model.emptyRecord
import org.neo4j.spec.graph.model.getOrThrow
import org.neo4j.spec.graph.model.index.IndexOptionJs
import org.neo4j.spec.graph.model.property.PropertyEditor
import org.neo4j.spec.graph.model.property.PropertyJs
import org.neo4j.spec.graph.model.property.propertyJs
import org.neo4j.spec.graph.model.property.rekeyRelationshipProperty
import org.neo4j.spec.graph.model.relationship.extension.RelationshipConstraintExtensionsJs
import org.neo4j.spec.graph.model.relationship.extension.RelationshipIndexEditor
import org.neo4j.spec.graph.model.relationship.extension.RelationshipIndexJs
import org.neo4j.spec.graph.model.relationship.extension.relationshipConstraintExtensionsJs
import org.neo4j.spec.graph.model.relationship.extension.relationshipIndexJs
import org.neo4j.spec.graph.model.remove

/**
 * **Experimental:** these JavaScript helpers (the `*Editor` classes and the plain `*Js` objects) are experimental
 * and may change or be removed in any release without notice.
 */
@JsExport
class RelationshipEditor {
    companion object {
        @JsStatic
        fun setType(relationship: RelationshipJs, type: String) {
            relationship.type = type
        }

        @JsStatic
        fun setSourceNode(relationship: RelationshipJs, node: String) {
            RelationshipTargetEditor.setNode(relationship.from, node)
        }

        @JsStatic
        fun setSourceLabel(relationship: RelationshipJs, label: String) {
            RelationshipTargetEditor.setLabel(relationship.from, label)
        }

        @JsStatic
        fun setTargetNode(relationship: RelationshipJs, node: String) {
            RelationshipTargetEditor.setNode(relationship.to, node)
        }

        @JsStatic
        fun setTargetLabel(relationship: RelationshipJs, label: String) {
            RelationshipTargetEditor.setLabel(relationship.to, label)
        }

        @JsStatic
        fun setReference(relationship: RelationshipJs, reference: String) {
            relationship.reference = reference
        }

        @JsStatic
        fun addAlias(relationship: RelationshipJs, alias: String) {
            if (!relationship.aliases.contains(alias)) {
                relationship.aliases += alias
            }
        }

        @JsStatic
        fun removeAlias(relationship: RelationshipJs, alias: String) {
            relationship.aliases = relationship.aliases.filter { it != alias }.toTypedArray()
        }

        @JsStatic
        fun setSourceCount(relationship: RelationshipJs, count: Int) {
            RelationshipTargetEditor.setCount(relationship.from, count)
        }

        @JsStatic
        fun setSourceMinCount(relationship: RelationshipJs, minCount: Int) {
            RelationshipTargetEditor.setMinCount(relationship.from, minCount)
        }

        @JsStatic
        fun setSourceMaxCount(relationship: RelationshipJs, maxCount: Int) {
            RelationshipTargetEditor.setMaxCount(relationship.from, maxCount)
        }

        @JsStatic
        fun setTargetCount(relationship: RelationshipJs, count: Int) {
            RelationshipTargetEditor.setCount(relationship.to, count)
        }

        @JsStatic
        fun setTargetMinCount(relationship: RelationshipJs, minCount: Int) {
            RelationshipTargetEditor.setMinCount(relationship.to, minCount)
        }

        @JsStatic
        fun setTargetMaxCount(relationship: RelationshipJs, maxCount: Int) {
            RelationshipTargetEditor.setMaxCount(relationship.to, maxCount)
        }

        /*
            Properties
         */

        @JsStatic
        fun addProperty(model: GraphModelJs, relationshipId: String): String {
            val relationship = model.relationships.getOrThrow(relationshipId, "Node")
            return relationship.properties.addUnique("property") { id ->
                propertyJs(id = id)
            }
        }

        @JsStatic
        fun removeProperty(model: GraphModelJs, relationshipId: String, propertyId: String) {
            val relationship = model.relationships.getOrThrow(relationshipId, "Node")
            relationship.properties.remove(propertyId)
        }

        @JsStatic
        fun setPropertyName(model: GraphModelJs, relationshipId: String, propertyId: String, name: String) {
            rekeyRelationshipProperty(model, relationshipId, propertyId, name)
        }

        // TODO neo4j type
        @JsStatic
        fun setPropertyType(model: GraphModelJs, relationshipId: String, propertyId: String, type: String) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setType(property, type)
        }

        @JsStatic
        fun setPropertyDimension(model: GraphModelJs, relationshipId: String, propertyId: String, dimension: Int?) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setDimension(property, dimension)
        }

        @JsStatic
        fun setPropertyMustExist(model: GraphModelJs, relationshipId: String, propertyId: String, mustExist: Boolean) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setMustExist(property, mustExist)
        }

        @JsStatic
        fun setPropertyUnique(model: GraphModelJs, relationshipId: String, propertyId: String, unique: Boolean) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setUnique(property, unique)
        }

        @JsStatic
        fun setPropertyKey(model: GraphModelJs, relationshipId: String, propertyId: String, key: Boolean) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setKey(property, key)
        }

        @JsStatic
        fun setPropertyReference(model: GraphModelJs, relationshipId: String, propertyId: String, reference: String) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setReference(property, reference)
        }

        @JsStatic
        fun setPropertyPattern(model: GraphModelJs, relationshipId: String, propertyId: String, pattern: String) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.setPattern(property, pattern)
        }

        @JsStatic
        fun addPropertyOneOf(model: GraphModelJs, relationshipId: String, propertyId: String, value: String) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.addOneOf(property, value)
        }

        @JsStatic
        fun removePropertyOneOf(model: GraphModelJs, relationshipId: String, propertyId: String, index: Int) {
            val property = getProperty(model, relationshipId, propertyId)
            PropertyEditor.removeOneOf(property, index)
        }

        private fun getProperty(model: GraphModelJs, relationshipId: String, propertyId: String): PropertyJs {
            val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
            val property = relationship.properties.getOrThrow(propertyId, "Property")
            return property
        }

        /*
            Constraints
         */

        @JsStatic
        fun addConstraint(
            model: GraphModelJs,
            relationshipId: String,
            type: String,
            properties: Array<String> = emptyArray(),
            extensions: RelationshipConstraintExtensionsJs = relationshipConstraintExtensionsJs()
        ): String {
            val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
            return relationship.constraints.addUnique("constraint") {
                relationshipConstraintJs(type, properties, extensions)
            }
        }

        @JsStatic
        fun setConstraintType(model: GraphModelJs, relationshipId: String, constraintId: String, type: String) {
            val constraint = getConstraint(model, relationshipId, constraintId)
            RelationshipConstraintEditor.setType(constraint, type)
        }

        @JsStatic
        fun addConstraintProperty(
            model: GraphModelJs,
            relationshipId: String,
            constraintId: String,
            propertyId: String
        ) {
            val constraint = getConstraint(model, relationshipId, constraintId)
            RelationshipConstraintEditor.addProperty(constraint, propertyId)
        }

        @JsStatic
        fun removeConstraintProperty(
            model: GraphModelJs,
            relationshipId: String,
            constraintId: String,
            propertyId: String
        ) {
            val constraint = getConstraint(model, relationshipId, constraintId)
            RelationshipConstraintEditor.removeProperty(constraint, propertyId)
        }

        private fun getConstraint(
            model: GraphModelJs,
            relationshipId: String,
            constraintId: String
        ): RelationshipConstraintJs {
            val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
            val constraint = relationship.constraints.getOrThrow(constraintId, "Constraint")
            return constraint
        }

        /*
            Indexes
         */

        @JsStatic
        fun addIndex(
            model: GraphModelJs,
            relationshipId: String,
            type: String,
            properties: Array<String> = emptyArray(),
            options: IndexOptionJs? = null,
            custom: Record<String, Any> = emptyRecord()
        ): String {
            val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
            return relationship.extensions.indexes.addUnique("index") {
                relationshipIndexJs(type, properties, options, custom)
            }
        }

        @JsStatic
        fun setIndexType(model: GraphModelJs, relationshipId: String, indexId: String, type: String) {
            val constraint = getIndex(model, relationshipId, indexId)
            RelationshipIndexEditor.setType(constraint, type)
        }

        @JsStatic
        fun addIndexProperty(model: GraphModelJs, relationshipId: String, indexId: String, propertyId: String) {
            val constraint = getIndex(model, relationshipId, indexId)
            RelationshipIndexEditor.addProperty(constraint, propertyId)
        }

        @JsStatic
        fun removeIndexProperty(model: GraphModelJs, relationshipId: String, indexId: String, propertyId: String) {
            val constraint = getIndex(model, relationshipId, indexId)
            RelationshipIndexEditor.removeProperty(constraint, propertyId)
        }

        @JsStatic
        fun setIndexOption(model: GraphModelJs, relationshipId: String, indexId: String, options: IndexOptionJs) {
            val constraint = getIndex(model, relationshipId, indexId)
            RelationshipIndexEditor.setOption(constraint, options)
        }

        @JsStatic
        fun removeIndexOption(model: GraphModelJs, relationshipId: String, indexId: String) {
            val constraint = getIndex(model, relationshipId, indexId)
            RelationshipIndexEditor.removeOption(constraint)
        }

        private fun getIndex(model: GraphModelJs, relationshipId: String, indexId: String): RelationshipIndexJs {
            val relationship = model.relationships.getOrThrow(relationshipId, "Relationship")
            val index = relationship.extensions.indexes.getOrThrow(indexId, "Index")
            return index
        }
    }
}
