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

package org.springdoc.core.providers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.swagger.v3.core.util.MapperCustomizer;
import io.swagger.v3.core.util.ObjectMapperFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.PropertyNamingStrategies;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tests the caching of the mappers of {@link ObjectMapperProvider}.
 *
 * @author bnasslahsen
 */
class ObjectMapperProviderTest {

	private static final MapperCustomizer SNAKE_CASE =
			(builder, target) -> builder.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

	@AfterEach
	void removeCustomizer() {
		ObjectMapperFactory.removeCustomizer(SNAKE_CASE);
	}

	@Test
	void mappersAreReusedWhileTheConfigurationIsUnchanged() {
		ObjectMapperProvider provider = new ObjectMapperProvider(new SpringDocConfigProperties());
		assertSame(provider.jsonMapper(), provider.jsonMapper());
		assertSame(provider.yamlMapper(), provider.yamlMapper());
		assertSame(provider.jsonWriterMapper(), provider.jsonWriterMapper());
		assertSame(provider.yamlWriterMapper(), provider.yamlWriterMapper());
	}

	@Test
	void mappersAreBuiltAgainWhenTheConfigurationChanges() {
		ObjectMapperProvider provider = new ObjectMapperProvider(new SpringDocConfigProperties());
		ObjectMapper jsonMapper = provider.jsonMapper();
		ObjectMapper jsonWriterMapper = provider.jsonWriterMapper();
		ObjectMapper yamlWriterMapper = provider.yamlWriterMapper();
		Person person = new Person();
		person.firstName = "Ada";
		assertEquals("{\"firstName\":\"Ada\"}", jsonMapper.writeValueAsString(person));

		ObjectMapperFactory.addCustomizer(SNAKE_CASE);

		assertNotSame(jsonMapper, provider.jsonMapper());
		assertNotSame(jsonWriterMapper, provider.jsonWriterMapper());
		assertNotSame(yamlWriterMapper, provider.yamlWriterMapper());
		assertEquals("{\"first_name\":\"Ada\"}", provider.jsonMapper().writeValueAsString(person));
		assertEquals("{\"first_name\":\"Ada\"}", provider.jsonWriterMapper().writeValueAsString(person));
		assertEquals("first_name: Ada", provider.yamlWriterMapper().writeValueAsString(person).replace("---", "").trim());
	}

	@Test
	void concurrentReadersGetTheSameMappers() throws Exception {
		ObjectMapperProvider provider = new ObjectMapperProvider(new SpringDocConfigProperties());
		ExecutorService executor = Executors.newFixedThreadPool(8);
		try {
			List<Callable<ObjectMapper>> tasks = new ArrayList<>();
			for (int i = 0; i < 64; i++)
				tasks.add(provider::jsonWriterMapper);
			ObjectMapper expected = provider.jsonWriterMapper();
			for (Future<ObjectMapper> future : executor.invokeAll(tasks))
				assertSame(expected, future.get());
		}
		finally {
			executor.shutdownNow();
		}
	}

	static class Person {

		public String firstName;

	}

}
