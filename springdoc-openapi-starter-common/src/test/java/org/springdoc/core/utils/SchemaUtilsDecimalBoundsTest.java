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
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.swagger.v3.oas.models.media.NumberSchema;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.NegativeOrZero;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.hibernate.validator.constraints.Range;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests numeric bounds and exclusivity when validation constraints are combined.
 *
 * @author ErickGCA
 * @author Vu Tien Trinh
 */
class SchemaUtilsDecimalBoundsTest {

	@DecimalMin(value = "0.5", inclusive = false)
	@DecimalMax(value = "9.5", inclusive = false)
	private BigDecimal exclusive;

	@DecimalMin("0.5")
	@DecimalMax("9.5")
	private BigDecimal inclusive;

	@Positive
	@Min(1)
	private BigDecimal positive;

	@Negative
	@Max(-1)
	private BigDecimal negative;

	@Min(1)
	@PositiveOrZero
	private BigDecimal nonNegative;

	@Positive
	@DecimalMin("0.5")
	private BigDecimal positiveDecimal;

	@PositiveOrZero
	@Positive
	private BigDecimal equalBounds;

	@NegativeOrZero
	@Negative
	private BigDecimal equalUpperBounds;

	@Range(min = -10, max = -1)
	@DecimalMin("-9.5")
	@NegativeOrZero
	private BigDecimal range;

	@Test
	void exclusiveBoundsKeepTheirValueInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("exclusive", OpenApiVersion.OPENAPI_3_0);

		assertEquals(new BigDecimal("0.5"), schema.getMinimum());
		assertTrue(schema.getExclusiveMinimum());
		assertEquals(new BigDecimal("9.5"), schema.getMaximum());
		assertTrue(schema.getExclusiveMaximum());
	}

	@Test
	void exclusiveBoundsKeepTheirValueInOpenApi31() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("exclusive", OpenApiVersion.OPENAPI_3_1);

		assertEquals(new BigDecimal("0.5"), schema.getExclusiveMinimumValue());
		assertEquals(new BigDecimal("9.5"), schema.getExclusiveMaximumValue());
		assertNull(schema.getMinimum());
		assertNull(schema.getExclusiveMinimum());
		assertNull(schema.getMaximum());
		assertNull(schema.getExclusiveMaximum());
	}

	@Test
	void inclusiveBoundsAreNotExclusive() throws NoSuchFieldException {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			Schema<?> schema = applyValidations("inclusive", version);

			assertEquals(new BigDecimal("0.5"), schema.getMinimum());
			assertEquals(new BigDecimal("9.5"), schema.getMaximum());
			assertNull(schema.getExclusiveMinimum());
			assertNull(schema.getExclusiveMinimumValue());
			assertNull(schema.getExclusiveMaximum());
			assertNull(schema.getExclusiveMaximumValue());
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void stricterInclusiveMinimumWins(boolean reverse) throws NoSuchFieldException {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			Schema<?> schema = applyValidations("positive", version, reverse);
			assertEquals(BigDecimal.ONE, schema.getMinimum());
			assertNull(schema.getExclusiveMinimum());
			if (version == OpenApiVersion.OPENAPI_3_1) {
				assertEquals(BigDecimal.ZERO, schema.getExclusiveMinimumValue());
			}
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void stricterInclusiveMaximumWins(boolean reverse) throws NoSuchFieldException {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			Schema<?> schema = applyValidations("negative", version, reverse);
			assertEquals(BigDecimal.ONE.negate(), schema.getMaximum());
			assertNull(schema.getExclusiveMaximum());
			if (version == OpenApiVersion.OPENAPI_3_1) {
				assertEquals(BigDecimal.ZERO, schema.getExclusiveMaximumValue());
			}
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void inclusiveBoundsKeepTheStricterValue(boolean reverse) throws NoSuchFieldException {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			Schema<?> schema = applyValidations("nonNegative", version, reverse);
			assertEquals(BigDecimal.ONE, schema.getMinimum());
			assertNull(schema.getExclusiveMinimum());

			Schema<?> ranged = applyValidations("range", version, reverse);
			assertEquals(new BigDecimal("-9.5"), ranged.getMinimum());
			assertEquals(BigDecimal.ONE.negate(), ranged.getMaximum());
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void stricterDecimalMinimumWins(boolean reverse) throws NoSuchFieldException {
		Schema<?> schema = applyValidations("positiveDecimal", OpenApiVersion.OPENAPI_3_0, reverse);
		assertEquals(new BigDecimal("0.5"), schema.getMinimum());
		assertNull(schema.getExclusiveMinimum());
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void equalBoundsPreferExclusive(boolean reverse) throws NoSuchFieldException {
		Schema<?> schema = applyValidations("equalBounds", OpenApiVersion.OPENAPI_3_0, reverse);
		assertEquals(BigDecimal.ZERO, schema.getMinimum());
		assertEquals(Boolean.TRUE, schema.getExclusiveMinimum());

		Schema<?> upper = applyValidations("equalUpperBounds", OpenApiVersion.OPENAPI_3_0, reverse);
		assertEquals(BigDecimal.ZERO, upper.getMaximum());
		assertEquals(Boolean.TRUE, upper.getExclusiveMaximum());
	}

	private Schema<?> applyValidations(String fieldName, OpenApiVersion version) throws NoSuchFieldException {
		return applyValidations(fieldName, version, false);
	}

	private Schema<?> applyValidations(String fieldName, OpenApiVersion version, boolean reverse)
			throws NoSuchFieldException {
		List<Annotation> annotations = Arrays
			.asList(SchemaUtilsDecimalBoundsTest.class.getDeclaredField(fieldName).getAnnotations());
		if (reverse) {
			Collections.reverse(annotations);
		}
		Schema<?> schema = new NumberSchema();
		SchemaUtils.applyValidationsToSchema(schema, annotations, version.getVersion());
		return schema;
	}

}
