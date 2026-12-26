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

package test.org.springdoc.api.v31.app187;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springdoc.core.providers.SpringWebProvider;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.v31.AbstractCommonTest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Building the document with the actuator endpoints does not add them to the handler methods
 * cached by the {@link SpringWebProvider}, which every group and locale shares.
 *
 * @author bnasslahsen
 */
@SpringBootTest
@TestPropertySource(properties = { "springdoc.show-actuator=true", "management.endpoints.web.exposure.include=health",
		Constants.SPRINGDOC_CACHE_DISABLED + "=true" })
public class SpringDocApp187Test extends AbstractCommonTest {

	@Autowired
	private SpringWebProvider springWebProvider;

	@Test
	void handlerMethodsOfTheProviderAreNotChanged() throws Exception {
		Map<?, ?> handlerMethods = springWebProvider.getHandlerMethods();
		int sizeBefore = handlerMethods.size();

		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk());

		assertThat(springWebProvider.getHandlerMethods()).hasSize(sizeBefore);
	}

	@SpringBootApplication
	@RestController
	static class SpringDocTestApp {

		@GetMapping("/hello")
		String hello() {
			return "hello";
		}

	}

}
