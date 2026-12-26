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

package org.springdoc.api;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springdoc.core.customizers.SpringDocCustomizers;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.core.providers.SpringDocProviders;
import org.springdoc.core.service.AbstractRequestService;
import org.springdoc.core.service.GenericResponseService;
import org.springdoc.core.service.OpenAPIService;
import org.springdoc.core.service.OperationService;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectFactory;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests the serialization of the OpenAPI description by {@link AbstractOpenApiResource}.
 *
 * @author bnasslahsen
 */
class OpenApiResourceWriterTest {

	@ParameterizedTest
	@CsvSource({ "false, false", "true, false", "false, true", "true, true" })
	void writtenBytesAreTheUtf8EncodingOfTheDescription(boolean prettyPrint, boolean orderByKeys) throws Exception {
		SpringDocConfigProperties properties = new SpringDocConfigProperties();
		properties.setWriterWithDefaultPrettyPrinter(prettyPrint);
		properties.setWriterWithOrderByKeys(orderByKeys);
		ObjectMapperProvider objectMapperProvider = new ObjectMapperProvider(properties);
		SpringDocProviders springDocProviders = mock(SpringDocProviders.class);
		when(springDocProviders.jsonMapper()).thenReturn(objectMapperProvider.jsonMapper());
		when(springDocProviders.yamlMapper()).thenReturn(objectMapperProvider.yamlMapper());
		ObjectFactory<OpenAPIService> openAPIServiceFactory = () -> mock(OpenAPIService.class);
		TestOpenApiResource resource = new TestOpenApiResource(openAPIServiceFactory, properties, springDocProviders);
		OpenAPI openAPI = new OpenAPI().info(new Info().title("Café 中文 \uD83D\uDE00").description("Line 1\nLine \"2\"").version("1.0"));

		byte[] json = resource.writeJsonValue(openAPI);
		assertArrayEquals(expected(objectMapperProvider.jsonMapper(), prettyPrint, openAPI), json);
		byte[] yaml = resource.writeYamlValue(openAPI);
		assertArrayEquals(expected(objectMapperProvider.yamlMapper(), prettyPrint, openAPI), yaml);
	}

	private static byte[] expected(ObjectMapper objectMapper, boolean prettyPrint, OpenAPI openAPI) throws Exception {
		String result = prettyPrint
				? objectMapper.writerWithDefaultPrettyPrinter().forType(OpenAPI.class).writeValueAsString(openAPI)
				: objectMapper.writerFor(OpenAPI.class).writeValueAsString(openAPI);
		return result.getBytes(StandardCharsets.UTF_8);
	}

	private static class TestOpenApiResource extends AbstractOpenApiResource {

		TestOpenApiResource(ObjectFactory<OpenAPIService> openAPIServiceFactory, SpringDocConfigProperties properties, SpringDocProviders springDocProviders) {
			super("test", openAPIServiceFactory, mock(AbstractRequestService.class), mock(GenericResponseService.class),
					mock(OperationService.class), properties, springDocProviders,
					new SpringDocCustomizers(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
		}

		@Override
		protected void getPaths(Map<String, Object> findRestControllers, Locale locale, OpenAPI openAPI) {
		}

	}

}
