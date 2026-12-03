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

package test.org.springdoc.api.v31.app28

import io.swagger.v3.core.converter.ModelConverters
import org.junit.jupiter.api.AfterAll
import org.springdoc.core.customizers.KotlinDefaultValueOptionalPropertyCustomizer
import org.springdoc.core.utils.Constants.SPRINGDOC_KOTLIN_DEFAULT_VALUE_OPTIONAL_PROPERTY_CUSTOMIZER_ENABLED
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.context.annotation.ComponentScan
import org.springframework.test.context.TestPropertySource
import test.org.springdoc.api.v31.AbstractKotlinSpringDocMVCTest

@TestPropertySource(properties = ["$SPRINGDOC_KOTLIN_DEFAULT_VALUE_OPTIONAL_PROPERTY_CUSTOMIZER_ENABLED=true"])
class SpringDocApp28Test : AbstractKotlinSpringDocMVCTest() {

	companion object {

		/**
		 * The model converters are shared by all the tests of the JVM: unregister the
		 * customizer, which is enabled by this test only.
		 */
		@JvmStatic
		@AfterAll
		fun unregisterCustomizer() {
			val modelConverters = ModelConverters.getInstance(true)
			modelConverters.converters
				.filterIsInstance<KotlinDefaultValueOptionalPropertyCustomizer>()
				.forEach { modelConverters.removeConverter(it) }
		}
	}

	@SpringBootApplication
	@ComponentScan(basePackages = ["org.springdoc", "test.org.springdoc.api.v31.app28"])
	class DemoApplication
}
