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

package test.org.springdoc.api.responseversion;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that media type API versions are documented when handlers inherit or omit produces.
 *
 * @author 6londe
 */
@ContextConfiguration(classes = ImplicitProducesApiVersionTest.TestApplication.class)
class ImplicitProducesApiVersionTest extends AbstractCommonTest {

	@ParameterizedTest
	@ValueSource(strings = { "/inherited-books", "/implicit-books" })
	void documentsEachVersionedResponse(String path) throws Exception {
		String responseContent = "$.paths['" + path + "'].get.responses['200'].content";
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
				.andExpect(jsonPath(responseContent + "['application/json;revision=1.0'].schema['$ref']")
						.value("#/components/schemas/BookV1"))
				.andExpect(jsonPath(responseContent + "['application/json;revision=2.0'].schema['$ref']")
						.value("#/components/schemas/BookV2"))
				.andExpect(jsonPath(responseContent + "['application/json']").doesNotExist())
				.andExpect(jsonPath(responseContent + "['*/*']").doesNotExist());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/inherited-books", "/implicit-books" })
	void selectsEachHandlerByAcceptVersion(String path) throws Exception {
		mockMvc.perform(get(path).accept("application/json;revision=1.0")).andExpect(status().isOk())
				.andExpect(jsonPath("$.title").value("Spring"))
				.andExpect(jsonPath("$.edition").doesNotExist());
		mockMvc.perform(get(path).accept("application/json;revision=2.0")).andExpect(status().isOk())
				.andExpect(jsonPath("$.title").value("Spring"))
				.andExpect(jsonPath("$.edition").value(2));
	}

	@SpringBootApplication
	@Import({ VersionConfiguration.class, InheritedProducesController.class, ImplicitProducesController.class })
	static class TestApplication {
	}

	@Configuration
	static class VersionConfiguration implements WebMvcConfigurer {

		@Override
		public void configureApiVersioning(ApiVersionConfigurer configurer) {
			configurer.useMediaTypeParameter(MediaType.APPLICATION_JSON, "revision")
					.setDefaultVersion("1.0");
		}
	}

	@RestController
	@RequestMapping(path = "/inherited-books", produces = MediaType.APPLICATION_JSON_VALUE)
	static class InheritedProducesController {

		@GetMapping(version = "1.0")
		public BookV1 getBookV1() {
			return new BookV1("Spring");
		}

		@GetMapping(version = "2.0")
		public BookV2 getBookV2() {
			return new BookV2("Spring", 2);
		}
	}

	@RestController
	@RequestMapping(path = "/implicit-books")
	static class ImplicitProducesController {

		@GetMapping(version = "1.0")
		public BookV1 getBookV1() {
			return new BookV1("Spring");
		}

		@GetMapping(version = "2.0")
		public BookV2 getBookV2() {
			return new BookV2("Spring", 2);
		}
	}

	record BookV1(String title) {
	}

	record BookV2(String title, int edition) {
	}
}
