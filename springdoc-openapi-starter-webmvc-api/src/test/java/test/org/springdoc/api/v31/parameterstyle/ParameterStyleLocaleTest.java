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

package test.org.springdoc.api.v31.parameterstyle;

import java.util.Locale;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that parameter styles are independent of the JVM default locale.
 *
 * @author junseokhub
 */
@Isolated
@SpringBootTest
class ParameterStyleLocaleTest extends AbstractCommonTest {

	@Test
	void generatesSimpleStyleWithTurkishDefaultLocale() throws Exception {
		Locale previous = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("tr-TR"));
			mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.paths['/items'].get.parameters[0].style").value("simple"));
		}
		finally {
			Locale.setDefault(previous);
		}
	}

	@SpringBootApplication
	@RestController
	static class TestApp {

		@GetMapping("/items")
		String items(@Parameter(style = ParameterStyle.SIMPLE) @RequestHeader("X-Label") String label) {
			return label;
		}
	}
}
