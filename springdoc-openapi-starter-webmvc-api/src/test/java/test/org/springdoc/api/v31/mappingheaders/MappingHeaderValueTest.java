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

package test.org.springdoc.api.v31.mappingheaders;

import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that documented header values match the request mapping conditions.
 *
 * @author junseokhub
 */
@SpringBootTest
class MappingHeaderValueTest extends AbstractCommonTest {

	@Test
	void preservesEqualsSignsInHeaderValues() throws Exception {
		mockMvc.perform(get("/jobs").header("Prefer", "wait=10")).andExpect(status().isOk());
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/jobs'].get.parameters[0].schema.enum[0]").value("wait=10"));
	}

	@Test
	void treatsInequalityInsideTheValueAsLiteralText() throws Exception {
		mockMvc.perform(get("/items").header("X-Filter", "state!=closed")).andExpect(status().isOk());
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/items'].get.parameters[0].name").value("X-Filter"))
				.andExpect(jsonPath("$.paths['/items'].get.parameters[0].schema.enum[0]").value("state!=closed"));
	}

	@Test
	void doesNotListAnExcludedValueAsAnAllowedValue() throws Exception {
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/reports'].get.parameters[0].name").value("X-Mode"))
				.andExpect(jsonPath("$.paths['/reports'].get.parameters[0].schema.enum").doesNotExist());
	}

	@Test
	void omitsHeadersThatMustBeAbsent() throws Exception {
		mockMvc.perform(get("/orders").header("X-Mode", "modern")).andExpect(status().isOk());
		mockMvc.perform(get("/orders").header("X-Mode", "modern").header("X-Legacy", "true"))
				.andExpect(status().isNotFound());
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/orders'].get.parameters.length()").value(1))
				.andExpect(jsonPath("$.paths['/orders'].get.parameters[0].name").value("X-Mode"))
				.andExpect(jsonPath("$.paths['/orders'].get.parameters[0].schema.enum[0]").value("modern"));
	}

	@Test
	void preservesLeadingExclamationMarkInHeaderNameWithValue() throws Exception {
		mockMvc.perform(get("/flags").header("!X-Flag", "enabled")).andExpect(status().isOk());
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/flags'].get.parameters[0].name").value("!X-Flag"))
				.andExpect(jsonPath("$.paths['/flags'].get.parameters[0].schema.enum[0]").value("enabled"));
	}

	@SpringBootApplication
	@RestController
	static class TestApp {

		@GetMapping(value = "/reports", headers = "X-Mode!=legacy")
		String reports() {
			return "reports";
		}

		@GetMapping(value = "/jobs", headers = "Prefer=wait=10")
		String jobs() {
			return "jobs";
		}

		@GetMapping(value = "/items", headers = "X-Filter=state!=closed")
		String items() {
			return "items";
		}

		@GetMapping(value = "/orders", headers = { "!X-Legacy", "X-Mode=modern" })
		String orders() {
			return "orders";
		}

		@GetMapping(value = "/flags", headers = "!X-Flag=enabled")
		String flags() {
			return "flags";
		}
	}
}
