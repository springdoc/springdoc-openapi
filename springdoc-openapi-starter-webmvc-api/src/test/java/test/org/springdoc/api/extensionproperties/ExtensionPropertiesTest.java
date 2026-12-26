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

package test.org.springdoc.api.extensionproperties;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.extensions.Extension;
import io.swagger.v3.oas.annotations.extensions.ExtensionProperty;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks that the properties of the extensions of {@code @OpenAPIDefinition}, of a request body
 * and of the contents of request bodies and responses are resolved like those of operations,
 * parameters and responses, when {@code springdoc.api-docs.resolve-extensions-properties} is
 * enabled, and kept as declared otherwise.
 *
 * @author bnasslahsen
 */
class ExtensionPropertiesTest {

	private static final String PLACEHOLDER = "${test.owner}";

	private static final String OWNER = "team-a";

	private static final String POST_ITEMS = "$.paths['/items'].post";

	private static final String GET_ITEMS = "$.paths['/items'].get";

	@SpringBootApplication
	@OpenAPIDefinition(extensions = @Extension(properties = @ExtensionProperty(name = "x-api-owner", value = PLACEHOLDER)))
	static class TestApplication {
	}

	@RestController
	static class ItemController {

		@PostMapping("/items")
		@io.swagger.v3.oas.annotations.parameters.RequestBody(
				extensions = @Extension(properties = @ExtensionProperty(name = "x-body-owner", value = PLACEHOLDER)),
				content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class),
						extensions = @Extension(properties = @ExtensionProperty(name = "x-request-media-owner", value = PLACEHOLDER))))
		@ApiResponse(responseCode = "200", description = "created",
				content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class),
						extensions = @Extension(properties = @ExtensionProperty(name = "x-response-media-owner", value = PLACEHOLDER))))
		String create(@RequestBody String item) {
			return item;
		}

		@GetMapping("/items")
		@Operation(responses = @ApiResponse(responseCode = "200", description = "found",
				content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class),
						extensions = @Extension(properties = @ExtensionProperty(name = "x-response-media-owner", value = PLACEHOLDER)))))
		String find() {
			return "item";
		}
	}

	@SpringBootTest
	@ContextConfiguration(classes = TestApplication.class)
	@TestPropertySource(properties = "test.owner=" + OWNER)
	abstract static class ExtensionPropertiesTests extends AbstractCommonTest {

		abstract String expectedValue();

		@Test
		void openApiDefinitionExtensions() throws Exception {
			apiDocs().andExpect(jsonPath("$['x-api-owner']").value(expectedValue()));
		}

		@Test
		void requestBodyExtensions() throws Exception {
			apiDocs().andExpect(jsonPath(POST_ITEMS + ".requestBody['x-body-owner']").value(expectedValue()));
		}

		@Test
		void requestBodyContentExtensions() throws Exception {
			apiDocs().andExpect(jsonPath(POST_ITEMS + ".requestBody.content['application/json']['x-request-media-owner']")
					.value(expectedValue()));
		}

		@Test
		void apiResponseContentExtensions() throws Exception {
			apiDocs().andExpect(jsonPath(POST_ITEMS + ".responses['200'].content['application/json']['x-response-media-owner']")
					.value(expectedValue()));
		}

		@Test
		void operationResponseContentExtensions() throws Exception {
			apiDocs().andExpect(jsonPath(GET_ITEMS + ".responses['200'].content['application/json']['x-response-media-owner']")
					.value(expectedValue()));
		}

		private ResultActions apiDocs() throws Exception {
			return mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk());
		}
	}

	@Nested
	@TestPropertySource(properties = "springdoc.api-docs.resolve-extensions-properties=true")
	class Resolved extends ExtensionPropertiesTests {

		@Override
		String expectedValue() {
			return OWNER;
		}
	}

	@Nested
	class NotResolvedByDefault extends ExtensionPropertiesTests {

		@Override
		String expectedValue() {
			return PLACEHOLDER;
		}
	}
}
