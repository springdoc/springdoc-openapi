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

package org.springdoc.core.customizers;

import java.lang.reflect.Method;
import java.util.Optional;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.AccessMode;
import org.junit.jupiter.api.Test;

import org.springframework.core.MethodParameter;
import org.springframework.data.web.PageableDefault;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the {@link Parameter} annotations built by {@link DataRestDelegatingMethodParameterCustomizer}.
 *
 * @author bnasslahsen
 */
class DataRestDelegatingMethodParameterCustomizerTest {

	private final DataRestDelegatingMethodParameterCustomizer customizer = new DataRestDelegatingMethodParameterCustomizer(Optional.empty(), Optional.empty());

	@Test
	void sizeParameterKeepsTheAttributesOfTheFieldAnnotation() throws Exception {
		Parameter original = Model.class.getDeclaredField("size").getAnnotation(Parameter.class);
		Parameter parameter = newParameter("size", pageableDefault(25));

		assertThat(parameter.annotationType()).isEqualTo(Parameter.class);
		assertThat(parameter.name()).isEqualTo(original.name());
		assertThat(parameter.in()).isEqualTo(ParameterIn.QUERY);
		assertThat(parameter.description()).isEqualTo(original.description());
		assertThat(parameter.required()).isTrue();
		assertThat(parameter.example()).isEqualTo("10");
		assertThat(parameter.validationGroups()).isEmpty();

		Schema schema = parameter.schema();
		assertThat(schema.type()).isEqualTo("integer");
		assertThat(schema.minimum()).isEqualTo("1");
		assertThat(schema.maximum()).isEqualTo("100");
		assertThat(schema.exclusiveMinimum()).isTrue();
		assertThat(schema.exclusiveMaximum()).isFalse();
		assertThat(schema.defaultValue()).isEqualTo("25");
		assertThat(schema.readOnly()).isTrue();
		assertThat(schema.writeOnly()).isFalse();
	}

	@Test
	void sortParameterGetsTheDefaultSortOfTheArraySchema() throws Exception {
		Parameter parameter = newParameter("sort", pageableDefault(25, "name"));

		ArraySchema array = parameter.array();
		assertThat(array.annotationType()).isEqualTo(ArraySchema.class);
		assertThat(array.schema().type()).isEqualTo("string");
		assertThat(array.arraySchema().defaultValue()).isEqualTo("[\"name,ASC\"]");
		assertThat(array.arraySchema().writeOnly()).isTrue();
		assertThat(array.arraySchema().readOnly()).isFalse();
	}

	private Parameter newParameter(String fieldName, PageableDefault pageableDefault) throws NoSuchMethodException {
		Method method = DataRestDelegatingMethodParameterCustomizerTest.class.getDeclaredMethod("handler", String.class);
		MethodParameter methodParameter = new MethodParameter(method, 0) {
			@Override
			public String getParameterName() {
				return fieldName;
			}

			@Override
			public Class<?> getContainingClass() {
				return Model.class;
			}
		};
		Optional<?> result = ReflectionTestUtils.invokeMethod(customizer, "getNewParameterAnnotationForField", methodParameter, pageableDefault, null);
		assertThat(result).isPresent();
		return (Parameter) result.get();
	}

	private static PageableDefault pageableDefault(int size, String... sort) throws NoSuchMethodException {
		String method = sort.length == 0 ? "withSize" : "withSort";
		return DataRestDelegatingMethodParameterCustomizerTest.class.getDeclaredMethod(method, Object.class).getParameters()[0].getAnnotation(PageableDefault.class);
	}

	@SuppressWarnings("unused")
	private void handler(String value) {
	}

	@SuppressWarnings("unused")
	private void withSize(@PageableDefault(size = 25) Object pageable) {
	}

	@SuppressWarnings("unused")
	private void withSort(@PageableDefault(size = 25, sort = "name") Object pageable) {
	}

	static class Model {

		@Parameter(in = ParameterIn.QUERY, description = "The page size", required = true, example = "10",
				schema = @Schema(type = "integer", minimum = "1", maximum = "100", exclusiveMinimum = true, accessMode = AccessMode.READ_ONLY))
		private Integer size;

		@Parameter(in = ParameterIn.QUERY, description = "The sort",
				array = @ArraySchema(schema = @Schema(type = "string"), arraySchema = @Schema(accessMode = AccessMode.WRITE_ONLY)))
		private String[] sort;

	}

}
