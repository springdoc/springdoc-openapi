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

package test.org.springdoc.api.v31.app298;

import java.util.List;

import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.jackson.ModelResolver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springdoc.core.converters.AdditionalModelsConverter;
import org.springdoc.core.converters.FileSupportConverter;
import org.springdoc.core.converters.ResponseSupportConverter;
import org.springdoc.core.converters.UniqueSchemaNameConverter;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.v31.AbstractSpringDocV31Test;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * With the {@link UniqueSchemaNameConverter} enabled (opt-in), enums and classes with the
 * same simple name in different packages have a schema each.
 *
 * @author ppuetsch
 */
@TestPropertySource(properties = Constants.SPRINGDOC_UNIQUE_SCHEMA_NAME_CONVERTER_ENABLED + "=true")
public class SpringDocApp298Test extends AbstractSpringDocV31Test {

	/**
	 * The converter is registered in the JVM-wide {@link ModelConverters} singleton, so
	 * it must be removed to avoid leaking into other tests.
	 */
	@AfterAll
	static void removeUniqueSchemaNameConverter() {
		ModelConverters instance = ModelConverters.getInstance(true);
		instance.getConverters()
			.stream()
			.filter(UniqueSchemaNameConverter.class::isInstance)
			.toList()
			.forEach(instance::removeConverter);
	}

	@Test
	void uniqueSchemaNameConverterRunsAfterWrapperAndReplacementConverters() {
		List<Class<? extends ModelConverter>> converterTypes = ModelConverters.getInstance(true)
			.getConverters()
			.stream()
			.map(ModelConverter::getClass)
			.toList();
		int uniqueIndex = converterTypes.indexOf(UniqueSchemaNameConverter.class);
		assertThat(uniqueIndex).isGreaterThan(converterTypes.indexOf(AdditionalModelsConverter.class))
			.isGreaterThan(converterTypes.indexOf(FileSupportConverter.class))
			.isGreaterThan(converterTypes.indexOf(ResponseSupportConverter.class))
			.isLessThan(converterTypes.indexOf(ModelResolver.class));
	}

	@SpringBootApplication
	static class SpringDocTestApp {

	}

}
