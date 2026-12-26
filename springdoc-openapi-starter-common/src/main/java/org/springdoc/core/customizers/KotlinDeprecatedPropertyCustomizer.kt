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

import com.fasterxml.jackson.databind.JavaType
import io.swagger.v3.core.converter.AnnotatedType
import io.swagger.v3.core.converter.ModelConverter
import io.swagger.v3.core.converter.ModelConverterContext
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.media.Schema
import org.springdoc.core.providers.ObjectMapperProvider
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.memberProperties

/**
 * Kotlin Deprecated PropertyCustomizer to handle Kotlin Deprecated annotations.
 * @author bnasslahsen
 */
class KotlinDeprecatedPropertyCustomizer(
	private val objectMapperProvider: ObjectMapperProvider
) : ModelConverter {

	override fun resolve(
		type: AnnotatedType,
		context: ModelConverterContext,
		chain: Iterator<ModelConverter>
	): Schema<*>? {
		if (!chain.hasNext()) return null
		// Resolve the next model in the chain
		val resolvedSchema = chain.next().resolve(type, context, chain)

		if (resolvedSchema?.`$ref` == null) return resolvedSchema
		val javaType: JavaType = objectMapperProvider.jsonMapper().constructType(type.type)
		if (!javaType.rawClass.isAnnotationPresent(Metadata::class.java)) return resolvedSchema
		val deprecatedProperties = try {
			javaType.rawClass.kotlin.memberProperties
				.mapNotNull { prop -> prop.findAnnotation<Deprecated>()?.let { prop.name to it } }
				.toMap()
		} catch (_: Exception) {
			return resolvedSchema
		} catch (_: LinkageError) {
			return resolvedSchema
		}
		if (deprecatedProperties.isEmpty()) return resolvedSchema
		val schema = context.definedModels[resolvedSchema.`$ref`.substring(Components.COMPONENTS_SCHEMAS_REF.length)]
			?: return resolvedSchema
		val jsonNames = KotlinPropertySupport.jsonNames(objectMapperProvider, javaType)
		deprecatedProperties.forEach { (kotlinName, deprecated) ->
			val property = schema.properties?.get(jsonNames[kotlinName] ?: kotlinName) ?: return@forEach
			property.deprecated = true
			if (deprecated.message.isNotBlank() && property.description.isNullOrBlank())
				property.description = deprecated.message
		}
		return resolvedSchema
	}
}
