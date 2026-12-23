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

package test.org.springdoc.api.parametercontent;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks that a parameter documented with its content can have a bean validation constraint.
 */
class ParameterContentConstraintTest {

	@SpringBootApplication
	static class TestApplication {
	}

	@RestController
	static class SearchController {

		@GetMapping("/search")
		String search(@Parameter(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
				schema = @Schema(implementation = Filter.class))) @RequestParam @Size(max = 100) String filter) {
			return filter;
		}
	}

	record Filter(String name) {
	}

	@Nested
	@TestPropertySource(properties = "springdoc.api-docs.version=openapi_3_0")
	class OpenApi30 extends ContentTests {
	}

	@Nested
	@TestPropertySource(properties = "springdoc.api-docs.version=openapi_3_1")
	class OpenApi31 extends ContentTests {
	}

	@ContextConfiguration(classes = TestApplication.class)
	abstract static class ContentTests extends AbstractCommonTest {

		@Test
		void keepsTheDocumentedContent() throws Exception {
			String parameter = "$.paths['/search'].get.parameters[0]";
			mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
					.andExpect(jsonPath(parameter + ".content['application/json'].schema.$ref")
							.value("#/components/schemas/Filter"))
					.andExpect(jsonPath(parameter + ".schema").doesNotExist());
		}
	}
}
