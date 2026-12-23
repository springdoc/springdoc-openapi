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

package test.org.springdoc.api.servers;

import java.util.List;
import java.util.Locale;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.servers.Server;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springdoc.api.AbstractOpenApiResource;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OpenApiLocaleCustomizer;
import org.springdoc.core.service.OpenAPIService;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks that the server URL of a request never ends up in the description returned to
 * another request: the cached description is shared by all the requests and serialized after
 * the lock is released, so it must not be modified per request.
 *
 * @author bnasslahsen
 */
class RequestServerUrlTest {

	private static final String VICTIM_URL = "http://victim.test";

	private static final String OTHER_URL = "http://other.test";

	private static final String APPENDED_URL = "https://api.example.com";

	private static final String GATEWAY_URL = "https://gateway.example.com";

	private static final String DECLARED_URL = "https://declared.example.com";

	@SpringBootApplication
	static class TestApplication {

		@Bean
		@ConditionalOnProperty(name = "test.servers", havingValue = "appending")
		OpenApiCustomizer appendingCustomizer() {
			return openApi -> openApi.addServersItem(new Server().url(APPENDED_URL));
		}

		@Bean
		@ConditionalOnProperty(name = "test.servers", havingValue = "rewriting")
		OpenApiCustomizer rewritingCustomizer() {
			return openApi -> {
				openApi.getServers().get(0).setUrl(GATEWAY_URL);
				openApi.addServersItem(new Server().url(APPENDED_URL));
			};
		}

		@Bean
		@ConditionalOnProperty(name = "test.servers", havingValue = "locale")
		OpenApiLocaleCustomizer localeCustomizer() {
			return (openApi, locale) -> {
				if (Locale.FRENCH.getLanguage().equals(locale.getLanguage()))
					openApi.addServersItem(new Server().url(APPENDED_URL));
			};
		}

		@Bean
		@ConditionalOnProperty(name = "test.servers", havingValue = "declared")
		OpenAPI declaredServersOpenAPI() {
			return new OpenAPI().servers(List.of(new Server().url(DECLARED_URL)));
		}
	}

	@RestController
	static class HelloController {

		@GetMapping("/hello")
		String hello() {
			return "hello";
		}
	}

	@SpringBootTest
	@ContextConfiguration(classes = TestApplication.class)
	abstract static class ServerUrlTests extends AbstractCommonTest {

		@Autowired
		private AbstractOpenApiResource openApiResource;

		OpenAPI getOpenApi(String serverBaseUrl, Locale locale) {
			return ReflectionTestUtils.invokeMethod(openApiResource, "getOpenApi", serverBaseUrl, locale);
		}

		OpenAPI getCachedOpenApi(Locale locale) {
			OpenAPIService openAPIService = (OpenAPIService) ReflectionTestUtils.getField(openApiResource, "openAPIService");
			return openAPIService.getCachedOpenAPI(locale);
		}

		static List<String> urls(OpenAPI openAPI) {
			return openAPI.getServers().stream().map(Server::getUrl).toList();
		}
	}

	@Nested
	class DefaultServers extends ServerUrlTests {

		@Test
		void descriptionBuiltForARequestIsNotChangedByTheNextOne() {
			Locale locale = Locale.forLanguageTag("de");
			OpenAPI victim = getOpenApi(VICTIM_URL, locale);
			OpenAPI other = getOpenApi(OTHER_URL, locale);
			assertThat(urls(victim)).containsExactly(VICTIM_URL);
			assertThat(urls(other)).containsExactly(OTHER_URL);
		}

		@Test
		void cachedDescriptionIsNotChangedByTheNextRequest() {
			Locale locale = Locale.forLanguageTag("es");
			getOpenApi(VICTIM_URL, locale);
			OpenAPI victim = getOpenApi(VICTIM_URL, locale);
			OpenAPI other = getOpenApi(OTHER_URL, locale);
			assertThat(urls(victim)).containsExactly(VICTIM_URL);
			assertThat(urls(other)).containsExactly(OTHER_URL);
			assertThat(urls(getCachedOpenApi(locale))).containsExactly(VICTIM_URL);
		}

		@Test
		void eachRequestGetsItsOwnServerUrl() throws Exception {
			mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL).header("Host", "other.test"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.servers[0].url").value(OTHER_URL));
			mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL).header("Host", "victim.test"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.servers[0].url").value(VICTIM_URL))
					.andExpect(jsonPath("$.servers[0].description").value(Constants.DEFAULT_SERVER_DESCRIPTION));
		}
	}

	@Nested
	@TestPropertySource(properties = "test.servers=appending")
	class AppendingCustomizer extends ServerUrlTests {

		@Test
		void generatedServerFollowsTheRequestAndAppendedServerIsKept() {
			Locale locale = Locale.forLanguageTag("de");
			OpenAPI other = getOpenApi(OTHER_URL, locale);
			OpenAPI victim = getOpenApi(VICTIM_URL, locale);
			assertThat(urls(other)).containsExactly(OTHER_URL, APPENDED_URL);
			assertThat(urls(victim)).containsExactly(VICTIM_URL, APPENDED_URL);
			assertThat(victim.getServers().get(0).getDescription()).isEqualTo(Constants.DEFAULT_SERVER_DESCRIPTION);
		}
	}

	@Nested
	@TestPropertySource(properties = "test.servers=rewriting")
	class RewritingCustomizer extends ServerUrlTests {

		@Test
		void serverRewrittenByTheCustomizerIsKept() {
			Locale locale = Locale.forLanguageTag("de");
			getOpenApi(OTHER_URL, locale);
			OpenAPI victim = getOpenApi(VICTIM_URL, locale);
			assertThat(urls(victim)).containsExactly(GATEWAY_URL, APPENDED_URL);
		}
	}

	@Nested
	@TestPropertySource(properties = "test.servers=locale")
	class LocaleCustomizer extends ServerUrlTests {

		@Test
		void serversCustomizedForAnotherLocaleDoNotFreezeTheGeneratedServer() {
			Locale english = Locale.forLanguageTag("en");
			getOpenApi(OTHER_URL, english);
			OpenAPI french = getOpenApi(VICTIM_URL, Locale.FRENCH);
			OpenAPI victim = getOpenApi(VICTIM_URL, english);
			assertThat(urls(french)).containsExactly(VICTIM_URL, APPENDED_URL);
			assertThat(urls(victim)).containsExactly(VICTIM_URL);
		}
	}

	@Nested
	@TestPropertySource(properties = "test.servers=declared")
	class DeclaredServers extends ServerUrlTests {

		@Test
		void declaredServersAreReturnedUnchanged() {
			Locale locale = Locale.forLanguageTag("de");
			getOpenApi(OTHER_URL, locale);
			OpenAPI victim = getOpenApi(VICTIM_URL, locale);
			assertThat(urls(victim)).containsExactly(DECLARED_URL);
			assertThat(victim).isSameAs(getCachedOpenApi(locale));
		}
	}
}
