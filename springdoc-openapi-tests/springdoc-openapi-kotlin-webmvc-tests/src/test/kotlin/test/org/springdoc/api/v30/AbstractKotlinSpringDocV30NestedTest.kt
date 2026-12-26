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

package test.org.springdoc.api.v30

import org.junit.jupiter.api.Test
import org.skyscreamer.jsonassert.JSONAssert
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.test.web.servlet.result.MockMvcResultMatchers
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Runs the application of the enclosing OpenAPI 3.1 test class with OpenAPI 3.0, and compares the result with
 * `results/3.0.1/appN.json`, N being the number of the enclosing test class. It has no superclass, so that the
 * configuration of the enclosing test class (profiles, properties, ...) applies unchanged.
 *
 * @author bnasslahsen
 */
@TestPropertySource(properties = ["springdoc.api-docs.version=openapi_3_0"])
abstract class AbstractKotlinSpringDocV30NestedTest {

	@Autowired
	lateinit var mockMvc: MockMvc

	@Test
	fun testApp() {
		val result = mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
			.andExpect(MockMvcResultMatchers.status().isOk).andReturn().response.contentAsString
		val testNumber = (javaClass.enclosingClass ?: javaClass).simpleName.replace("[^0-9]".toRegex(), "")
		val path = Paths.get(javaClass.classLoader.getResource("results/3.0.1/app$testNumber.json")!!.toURI())
		JSONAssert.assertEquals(String(Files.readAllBytes(path), StandardCharsets.UTF_8), result, true)
	}

}
