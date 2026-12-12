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

package org.springdoc.core.service

import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.media.Schema
import jakarta.validation.constraints.Size
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springdoc.core.converters.KotlinInlineClassUnwrappingConverter
import org.springdoc.core.models.ParameterInfo
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springdoc.core.providers.ObjectMapperProvider
import org.springdoc.core.providers.WebConversionServiceProvider
import org.springdoc.core.utils.PropertyResolverUtils
import org.springframework.core.MethodParameter
import org.springframework.web.bind.annotation.RequestParam
import java.util.Optional

/**
 * Tests the schema calculation of [GenericParameterService] for Kotlin value class parameters.
 *
 * @author Mattias-Sehlstedt
 */
class GenericParameterServiceKotlinInlineTest {

	@JvmInline
	value class Name(val value: String)

	class Plain(val value: String)

	class TestController {
		fun hello(@RequestParam @Size(max = 255) name: Name): String = "Hello"

		fun plain(@RequestParam plain: Plain): String = "Hello"
	}

	private val properties = SpringDocConfigProperties()

	private val objectMapperProvider = ObjectMapperProvider(properties)

	private val inlineConverter = KotlinInlineClassUnwrappingConverter(objectMapperProvider)

	private val webConversionServiceProvider = mock(WebConversionServiceProvider::class.java)

	private val genericParameterService = GenericParameterService(
		PropertyResolverUtils(null, null, properties),
		Optional.of(webConversionServiceProvider),
		objectMapperProvider,
		Optional.empty()
	)

	@BeforeEach
	fun registerConverter() {
		ModelConverters.getInstance(true).addConverter(inlineConverter)
	}

	@AfterEach
	fun removeConverter() {
		ModelConverters.getInstance(true).removeConverter(inlineConverter)
	}

	@Test
	fun inlineValueClassParameterIsNotRemappedBySpringConverters() {
		// Simulates the converter lookup returning an arbitrary source type for String
		`when`(webConversionServiceProvider.getSpringConvertedType(String::class.java))
			.thenReturn(Int::class.javaObjectType)

		val schema = calculateSchema("hello", "name")

		assertThat(typeOf(schema)).isEqualTo("string")
		assertThat(schema.maxLength).isEqualTo(255)
		assertThat(schema.minLength).isEqualTo(0)
	}

	@Test
	fun nonInlineParameterStillUsesSpringConvertedType() {
		`when`(webConversionServiceProvider.getSpringConvertedType(Plain::class.java))
			.thenReturn(String::class.java)

		val schema = calculateSchema("plain", "plain")

		assertThat(typeOf(schema)).isEqualTo("string")
	}

	private fun calculateSchema(methodNamePrefix: String, parameterName: String): Schema<*> {
		// Methods taking value classes get a mangled JVM name (e.g. hello-imKZr6c)
		val method = TestController::class.java.declaredMethods.single { it.name.startsWith(methodNamePrefix) }
		val parameterInfo = ParameterInfo(parameterName, MethodParameter(method, 0), genericParameterService, null)
		return genericParameterService.calculateSchema(Components(), parameterInfo, null, null)
	}

	private fun typeOf(schema: Schema<*>): String? = schema.type ?: schema.types?.singleOrNull()
}
