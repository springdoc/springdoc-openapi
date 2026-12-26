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

package test.org.springdoc.api.v30;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.is;
import static org.skyscreamer.jsonassert.JSONAssert.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the application of the enclosing OpenAPI 3.1 test class with OpenAPI 3.0, and compares the result with
 * {@code results/3.0.1/appN.json}, N being the number of the enclosing test class. It has no superclass, so that
 * the configuration of the enclosing test class (profiles, properties, ...) applies unchanged.
 *
 * @author bnasslahsen
 */
@TestPropertySource(properties = { "springdoc.api-docs.version=openapi_3_0" })
public abstract class AbstractSpringDocV30NestedTest {

	@Autowired
	protected MockMvc mockMvc;

	@Test
	protected void testApp() throws Exception {
		String testNumber = getClass().getNestHost().getSimpleName().replaceAll("[^0-9]", "");
		MvcResult mockMvcResult = mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
				.andExpect(jsonPath("$.openapi", is("3.0.1"))).andReturn();
		String result = mockMvcResult.getResponse().getContentAsString();
		String fileName = "results/3.0.1/app" + testNumber + ".json";
		Path path = Paths.get(AbstractSpringDocV30NestedTest.class.getClassLoader().getResource(fileName).toURI());
		assertEquals(new String(Files.readAllBytes(path), StandardCharsets.UTF_8), result, true);
	}

}
