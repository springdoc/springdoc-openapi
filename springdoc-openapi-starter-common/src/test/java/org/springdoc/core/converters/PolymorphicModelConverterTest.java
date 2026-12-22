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

package org.springdoc.core.converters;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonView;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.media.DiscriminatorMapping;
import io.swagger.v3.oas.models.media.Schema;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the subtypes listed in a polymorphic property's oneOf.
 *
 * @author DongKey777
 */
class PolymorphicModelConverterTest {

	@Test
	void includesOnlySubtypesForTheActiveJsonView() {
		ObjectMapperProvider provider = new ObjectMapperProvider(new SpringDocConfigProperties());
		ModelConverters converters = new ModelConverters(true);
		converters.addConverter(new PolymorphicModelConverter(provider));
		JsonView view = Book.class.getAnnotation(JsonView.class);

		AnnotatedType type = new AnnotatedType(Book.class).jsonViewAnnotation(view);
		Schema<?> book = converters.resolveAsResolvedSchema(type).schema;
		Schema<?> locators = book.getProperties().get("locators");

		assertThat(locators.getItems().getOneOf()).extracting(Schema::get$ref)
				.containsExactlyInAnyOrder("#/components/schemas/Epub_Full", "#/components/schemas/Pdf_Full");
	}

	interface Full {
	}

	@JsonView(Full.class)
	record Book(List<Locator> locators) {
	}

	@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
	@JsonSubTypes({ @JsonSubTypes.Type(Epub.class), @JsonSubTypes.Type(Pdf.class) })
	@io.swagger.v3.oas.annotations.media.Schema(discriminatorProperty = "type", discriminatorMapping = {
			@DiscriminatorMapping(value = "epub", schema = Epub.class),
			@DiscriminatorMapping(value = "pdf", schema = Pdf.class) })
	interface Locator {
	}

	record Epub(String href) implements Locator {
	}

	record Pdf(int page) implements Locator {
	}

}
