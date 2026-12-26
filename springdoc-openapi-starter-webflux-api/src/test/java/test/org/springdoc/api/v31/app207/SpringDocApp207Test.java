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

package test.org.springdoc.api.v31.app207;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.v31.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The OpenAPI description is built off the event loop, on the bounded elastic scheduler.
 *
 * @author bnasslahsen
 */
@WebFluxTest
public class SpringDocApp207Test extends AbstractCommonTest {

	private static final AtomicReference<String> BUILD_THREAD = new AtomicReference<>();

	@Test
	void descriptionIsBuiltOnTheBoundedElasticScheduler() {
		webTestClient.get().uri(Constants.DEFAULT_API_DOCS_URL).exchange().expectStatus().isOk();
		assertThat(BUILD_THREAD.get()).startsWith("boundedElastic");
	}

	@SpringBootApplication
	@ComponentScan(basePackages = { "org.springdoc", "test.org.springdoc.api.v31.app207" })
	static class SpringDocTestApp {

		@Bean
		OpenApiCustomizer threadRecordingCustomizer() {
			return openApi -> BUILD_THREAD.set(Thread.currentThread().getName());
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
