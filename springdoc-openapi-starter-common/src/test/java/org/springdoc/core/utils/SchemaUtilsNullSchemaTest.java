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

package org.springdoc.core.utils;

import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.NegativeOrZero;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.Range;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * A parameter documented with {@code @Parameter(content = ...)} has no schema, so its constraints
 * have nothing to be applied to.
 *
 * @author AurkoDatta
 */
class SchemaUtilsNullSchemaTest {

	@ParameterizedTest
	@MethodSource("constraints")
	void constraintWithoutSchema(Annotation constraint) {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			assertDoesNotThrow(() -> SchemaUtils.applyValidationsToSchema(null, List.of(constraint), version.getVersion()));
		}
	}

	private static Stream<Annotation> constraints() throws NoSuchMethodException {
		return Arrays.stream(SchemaUtilsNullSchemaTest.class.getDeclaredMethod("constrained", String.class)
				.getParameterAnnotations()[0]);
	}

	private void constrained(@DecimalMax("1") @DecimalMin("1") @Max(1) @Min(1) @Negative @NegativeOrZero @NotNull
			@Pattern(regexp = "a") @Positive @PositiveOrZero @Range @Size String value) {
	}

}
