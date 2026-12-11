/*
 * Copyright 2019-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springdoc.core.customizers

import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.media.Schema
import org.springdoc.core.annotations.InputModel
import org.springdoc.core.providers.ObjectMapperProvider
import tools.jackson.databind.JavaType
import kotlin.reflect.KAnnotatedElement
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.javaField
import kotlin.reflect.jvm.javaGetter

/**
 * Removes from the `required` list of a schema the properties of a Kotlin class whose primary
 * constructor parameter has a default value.
 *
 * `jackson-module-kotlin` reports a non-null property with a default value as required for
 * serialization, so it ends up in `required`, although a client may omit it and the default
 * applies. This customizer lists such a property as optional. A property annotated with
 * `@Schema(requiredMode = REQUIRED)` stays required.
 *
 * The schema of a class is built once, so a class used as a request and as a response gets the
 * same `required` list. For this reason the customizer only changes the classes annotated with
 * [InputModel], unless it is enabled for all the classes with
 * `springdoc.model-converters.kotlin-default-value-optional-property-customizer.enabled=true`.
 *
 * See: https://github.com/springdoc/springdoc-openapi/issues/3463
 *
 * @param objectMapperProvider the object mapper provider
 * @param enabledForAllClasses whether the customizer changes every Kotlin class, and not only the
 * classes annotated with [InputModel]
 */
class KotlinDefaultValueOptionalPropertyCustomizer(
	private val objectMapperProvider: ObjectMapperProvider,
	private val enabledForAllClasses: Boolean = false
) : ModelConverter {

	override fun resolve(type: AnnotatedType, context: ModelConverterContext, chain: Iterator<ModelConverter>): Schema<*>? {
		if (!chain.hasNext())
			return null
		val resolvedSchema = chain.next().resolve(type, context, chain)
		val javaType = try {
			objectMapperProvider.jsonMapper().constructType(type.type)
		} catch (_: Exception) {
			return resolvedSchema
		}
		val rawClass = javaType.rawClass
		if (rawClass == null || rawClass.annotations.none { it.annotationClass.java.name == KOTLIN_METADATA })
			return resolvedSchema
		if (!enabledForAllClasses && !rawClass.isAnnotationPresent(InputModel::class.java))
			return resolvedSchema
		val targetSchema = resolveTargetSchema(resolvedSchema, context) ?: return resolvedSchema
		val required = targetSchema.required
		if (required.isNullOrEmpty())
			return resolvedSchema
		val optionalProperties = findOptionalProperties(javaType)
		if (optionalProperties.isEmpty())
			return resolvedSchema
		val remaining = required.filterNot { it in optionalProperties }
		if (remaining.size != required.size)
			targetSchema.required = remaining.ifEmpty { null }
		return resolvedSchema
	}

	/**
	 * Finds the JSON names of the properties that have a default value in the primary
	 * constructor and are not explicitly marked as required.
	 *
	 * @param javaType the java type of the model
	 * @return the names of the optional properties, possibly empty
	 */
	private fun findOptionalProperties(javaType: JavaType): Set<String> {
		val optionalKotlinNames = try {
			val kotlinClass = javaType.rawClass.kotlin
			val constructor = kotlinClass.primaryConstructor ?: return emptySet()
			val propertiesByName = kotlinClass.memberProperties.associateBy { it.name }
			constructor.parameters.mapNotNullTo(LinkedHashSet()) { parameter ->
				if (!parameter.isOptional)
					return@mapNotNullTo null
				val property = parameter.name?.let { propertiesByName[it] } ?: return@mapNotNullTo null
				val annotatedElements = listOf<KAnnotatedElement>(parameter, property)
				val annotations = annotatedElements.flatMap { it.annotations } +
						listOfNotNull(property.javaField, property.javaGetter).flatMap { it.annotations.asList() }
				val explicitlyRequired = annotations.any {
					it is io.swagger.v3.oas.annotations.media.Schema && it.requiredMode == io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
				}
				if (explicitlyRequired) null else property.name
			}
		} catch (_: Throwable) {
			return emptySet()
		}
		if (optionalKotlinNames.isEmpty())
			return optionalKotlinNames
		// The schema properties are keyed by their JSON names, which differ from the Kotlin
		// names when renamed with @JsonProperty or @JsonNaming: map them through Jackson.
		val definitions = try {
			objectMapperProvider.jsonMapper()._serializationContext().introspectBeanDescription(javaType).findProperties()
		} catch (_: Exception) {
			return optionalKotlinNames
		}
		val result = LinkedHashSet<String>()
		val mappedKotlinNames = HashSet<String>()
		for (definition in definitions) {
			if (definition.internalName in optionalKotlinNames) {
				result.add(definition.name)
				mappedKotlinNames.add(definition.internalName)
			}
		}
		optionalKotlinNames.filterNotTo(result) { it in mappedKotlinNames }
		return result
	}

	/**
	 * Resolves the schema that carries the model's properties: the defined model of a
	 * `$ref`, or the resolved schema itself.
	 *
	 * @param resolvedSchema the resolved schema
	 * @param context the context
	 * @return the target schema
	 */
	private fun resolveTargetSchema(resolvedSchema: Schema<*>?, context: ModelConverterContext): Schema<*>? {
		if (resolvedSchema == null)
			return null
		val ref = resolvedSchema.`$ref`
		if (ref != null)
			return context.definedModels[ref.removePrefix(Components.COMPONENTS_SCHEMAS_REF)]
		return if (resolvedSchema.properties != null) resolvedSchema else null
	}

	private companion object {

		/**
		 * The annotation Kotlin adds to every Kotlin class.
		 */
		const val KOTLIN_METADATA = "kotlin.Metadata"
	}
}
