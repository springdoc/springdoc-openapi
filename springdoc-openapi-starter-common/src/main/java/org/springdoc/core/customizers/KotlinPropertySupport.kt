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

import org.springdoc.core.providers.ObjectMapperProvider
import tools.jackson.databind.JavaType

/**
 * Helpers shared by the Kotlin model customizers.
 *
 * @author bnasslahsen
 */
internal object KotlinPropertySupport {

	/**
	 * The JSON names of the properties of a type, keyed by their Kotlin names. They differ when a
	 * property is renamed with `@JsonProperty` or `@JsonNaming`; schema properties use the JSON names.
	 *
	 * @param objectMapperProvider the object mapper provider
	 * @param javaType the type
	 * @return the JSON names by Kotlin name, empty when Jackson cannot introspect the type
	 */
	fun jsonNames(objectMapperProvider: ObjectMapperProvider, javaType: JavaType): Map<String, String> =
		try {
			objectMapperProvider.jsonMapper()._serializationContext().introspectBeanDescription(javaType)
				.findProperties().associate { it.internalName to it.name }
		} catch (_: Exception) {
			emptyMap()
		}
}
