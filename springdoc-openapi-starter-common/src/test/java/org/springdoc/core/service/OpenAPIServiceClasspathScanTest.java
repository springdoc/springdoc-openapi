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

package org.springdoc.core.service;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.service.scan.ScannedWebhooks;

import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that the auto-configuration packages are scanned once for the annotated classes, unless the cache is
 * disabled.
 *
 * @author bnasslahsen
 */
class OpenAPIServiceClasspathScanTest {

	@Test
	void annotatedClassesAreScannedOnce() {
		OpenAPIService openAPIService = openApiService(false);

		assertThat(openAPIService.getWebhooksClasses()).containsExactly(ScannedWebhooks.class);
		Map<?, ?> annotatedClasses = annotatedClassesOf(openAPIService);
		assertThat(annotatedClasses).hasSize(1);
		Object scanned = annotatedClasses.values().iterator().next();

		assertThat(openAPIService.getWebhooksClasses()).containsExactly(ScannedWebhooks.class);
		assertThat(annotatedClassesOf(openAPIService).values()).singleElement().isSameAs(scanned);
	}

	@Test
	void annotatedClassesAreScannedOnEachBuildWhenTheCacheIsDisabled() {
		OpenAPIService openAPIService = openApiService(true);

		assertThat(openAPIService.getWebhooksClasses()).containsExactly(ScannedWebhooks.class);
		assertThat(openAPIService.getWebhooksClasses()).containsExactly(ScannedWebhooks.class);
		assertThat(annotatedClassesOf(openAPIService)).isEmpty();
	}

	private static OpenAPIService openApiService(boolean cacheDisabled) {
		SpringDocConfigProperties properties = new SpringDocConfigProperties();
		properties.getCache().setDisabled(cacheDisabled);
		GenericApplicationContext context = new GenericApplicationContext();
		AutoConfigurationPackages.register(context, ScannedWebhooks.class.getPackageName());
		context.refresh();
		OpenAPIService openAPIService = new OpenAPIService(Optional.empty(), null, properties, null, Optional.empty(),
				Optional.empty(), Optional.empty());
		openAPIService.setApplicationContext(context);
		return openAPIService;
	}

	private static Map<?, ?> annotatedClassesOf(OpenAPIService openAPIService) {
		return (Map<?, ?>) ReflectionTestUtils.getField(openAPIService, "annotatedClasses");
	}

}
