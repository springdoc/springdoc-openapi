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

package org.springdoc.core.properties;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that the generated configuration metadata documents the defaults that the
 * {@code @ConditionalOnProperty(matchIfMissing = true)} conditions really apply.
 *
 * @author bnasslahsen
 */
class SpringDocConfigurationMetadataTest {

	@ParameterizedTest
	@ValueSource(strings = { "springdoc.api-docs.enabled", "springdoc.enable-extra-schemas",
			"springdoc.sort-converter.enabled", "springdoc.model-converters.deprecating-converter.enabled",
			"springdoc.model-converters.polymorphic-converter.enabled", "springdoc.model-converters.pageable-converter.enabled" })
	void enabledByDefault(String property) throws IOException {
		assertThat(defaultValue(property)).isTrue();
	}

	private static boolean defaultValue(String property) throws IOException {
		try (InputStream metadata = SpringDocConfigurationMetadataTest.class.getResourceAsStream("/META-INF/spring-configuration-metadata.json")) {
			for (JsonNode node : JsonMapper.builder().build().readTree(metadata).get("properties"))
				if (property.equals(node.get("name").asText()))
					return node.path("defaultValue").asBoolean(false);
		}
		throw new IllegalStateException("No metadata for " + property);
	}

}
