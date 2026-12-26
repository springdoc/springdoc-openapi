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

package test.org.springdoc.api.v31.app296;

import java.util.Locale;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Webhooks are resolved with the locale selected from {@code springdoc.allowed-locales}, like the
 * rest of the document, and not with the locale of the request.
 *
 * @author bnasslahsen
 */
@SpringBootTest
@TestPropertySource(properties = { "springdoc.allowed-locales=en-US", "springdoc.api-docs.version=OPENAPI_3_1",
		Constants.SPRINGDOC_CACHE_DISABLED + "=true" })
public class SpringDocApp296Test extends AbstractCommonTest {

	private static Locale defaultLocale;

	@BeforeAll
	static void init() {
		defaultLocale = Locale.getDefault();
		Locale.setDefault(Locale.US);
	}

	@AfterAll
	static void clean() {
		Locale.setDefault(defaultLocale);
	}

	@Test
	void webhookUsesTheSelectedLocale() throws Exception {
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL).locale(Locale.CHINESE)
						.header(HttpHeaders.ACCEPT_LANGUAGE, Locale.CHINESE.toLanguageTag()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.webhooks.newPet.post.description", is("This is a test message")));
	}

	@SpringBootApplication
	static class SpringDocTestApp {

	}

}
