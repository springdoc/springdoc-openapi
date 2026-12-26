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

package org.springdoc.core.configuration;

import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocWebServerConfiguration.SpringDocWebServerContext;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Tests that the application can provide its own {@link SpringDocWebServerContext}.
 *
 * @author bnasslahsen
 */
class SpringDocWebServerConfigurationTest {

	@Test
	void userWebServerContextReplacesTheDefaultOne() {
		new ApplicationContextRunner()
				.withUserConfiguration(CustomWebServerContextConfiguration.class)
				.withConfiguration(AutoConfigurations.of(SpringDocWebServerConfiguration.EmbeddedWebServerConfiguration.class))
				.run(context -> assertThat(context).getBeans(SpringDocWebServerContext.class)
						.containsOnlyKeys("customWebServerContext"));
	}

	@Configuration(proxyBeanMethods = false)
	static class CustomWebServerContextConfiguration {

		@Bean
		SpringDocWebServerContext customWebServerContext() {
			return mock(SpringDocWebServerContext.class);
		}
	}

}
