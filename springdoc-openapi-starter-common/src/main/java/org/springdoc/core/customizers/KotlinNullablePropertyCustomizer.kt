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

import tools.jackson.databind.JavaType
import org.springdoc.core.providers.ObjectMapperProvider
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.isSubclassOf
import kotlin.reflect.full.memberProperties

/**
 * Marks schema properties as nullable for Kotlin data class fields whose
 * return type is marked nullable (`Type?`).
 *
 * See: https://github.com/springdoc/springdoc-openapi/issues/906
 *
 * @author Jeffrey Blayney
 * @author Donghyuk Kang
 * @see AbstractNullablePropertyCustomizer
 */
class KotlinNullablePropertyCustomizer(
	objectMapperProvider: ObjectMapperProvider
) : AbstractNullablePropertyCustomizer(objectMapperProvider) {

	override fun findNullableProperties(javaType: JavaType): Set<String> =
		findProperties(javaType) { it.isMarkedNullable }

	override fun findNullableElementProperties(javaType: JavaType): Set<String> =
		findProperties(javaType) { hasNullableElement(it) }

	/**
	 * Whether the type is a collection, array or map whose elements (or values) are marked
	 * nullable, e.g. `List<String?>` or `Map<String, Int?>`.
	 */
	private fun hasNullableElement(type: KType): Boolean {
		val classifier = type.classifier as? KClass<*> ?: return false
		val elementIndex = when {
			classifier.isSubclassOf(Map::class) -> 1
			classifier.isSubclassOf(Iterable::class) || classifier.java.isArray -> 0
			else -> return false
		}
		return type.arguments.getOrNull(elementIndex)?.type?.isMarkedNullable == true
	}

	private fun findProperties(javaType: JavaType, predicate: (KType) -> Boolean): Set<String> {
		val kotlinClass = try {
			javaType.rawClass.kotlin
		} catch (_: Throwable) {
			return emptySet()
		}
		val nullableKotlinNames = kotlinClass.memberProperties
			.filter { predicate(it.returnType) }
			.mapTo(LinkedHashSet()) { it.name }
		if (nullableKotlinNames.isEmpty())
			return nullableKotlinNames
		// The schema properties are keyed by their JSON names, which differ from the Kotlin
		// names when renamed with @JsonProperty or @JsonNaming: map them through Jackson.
		val definitions = try {
			objectMapperProvider.jsonMapper()._serializationContext().introspectBeanDescription(javaType).findProperties()
		} catch (_: Exception) {
			return nullableKotlinNames
		}
		val result = LinkedHashSet<String>()
		val mappedKotlinNames = HashSet<String>()
		for (definition in definitions) {
			if (definition.internalName in nullableKotlinNames) {
				result.add(definition.name)
				mappedKotlinNames.add(definition.internalName)
			}
		}
		nullableKotlinNames.filterNotTo(result) { it in mappedKotlinNames }
		return result
	}
}
