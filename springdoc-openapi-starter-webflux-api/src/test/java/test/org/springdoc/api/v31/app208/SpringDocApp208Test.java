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

package test.org.springdoc.api.v31.app208;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiLocaleCustomizer;
import org.springdoc.core.service.OpenAPIService;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.v31.AbstractCommonTest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * With an {@code OpenApiLocaleCustomizer}, the description is built and cached for each locale.
 *
 * @author bnasslahsen
 */
@WebFluxTest
public class SpringDocApp208Test extends AbstractCommonTest {

	@Autowired
	private OpenAPIService openAPIService;

	@Test
	void descriptionIsCachedForEachLocale() {
		webTestClient.get().uri(Constants.DEFAULT_API_DOCS_URL).header("Accept-Language", "fr").exchange().expectStatus().isOk();
		webTestClient.get().uri(Constants.DEFAULT_API_DOCS_URL).header("Accept-Language", "de").exchange().expectStatus().isOk();
		assertThat((Map<?, ?>) ReflectionTestUtils.getField(openAPIService, "cachedOpenAPI")).hasSize(2);
	}

	@SpringBootApplication
	@ComponentScan(basePackages = { "org.springdoc", "test.org.springdoc.api.v31.app208" })
	static class SpringDocTestApp {

		@Bean
		OpenApiLocaleCustomizer localeCustomizer() {
			return (openApi, locale) -> openApi.getInfo().description(locale.toLanguageTag());
		}

	}

	@RestController
	static class HelloController {

		@GetMapping("/hello")
		String hello() {
			return "hello";
		}

	}

}
