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
import java.util.List;

import io.swagger.v3.oas.models.media.NumberSchema;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests numeric bounds and their exclusive flags.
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
	private BigDecimal positiveWithMin;

	@Negative
	@Max(-1)
	private BigDecimal negativeWithMax;

	@Positive
	@DecimalMin("0.5")
	private BigDecimal positiveWithDecimalMin;

	@Min(2)
	@DecimalMin("1")
	private BigDecimal orderedMinimum;

	@Positive
	@Min(0)
	private BigDecimal sameMinimum;

	@Min(2)
	private BigDecimal minimum;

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

	@Test
	void minReplacesPositiveInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("positiveWithMin", OpenApiVersion.OPENAPI_3_0);

		assertEquals(BigDecimal.ONE, schema.getMinimum());
		assertNull(schema.getExclusiveMinimum());
	}

	@Test
	void maxReplacesNegativeInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("negativeWithMax", OpenApiVersion.OPENAPI_3_0);

		assertEquals(BigDecimal.ONE.negate(), schema.getMaximum());
		assertNull(schema.getExclusiveMaximum());
	}

	@Test
	void decimalMinReplacesPositiveInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("positiveWithDecimalMin", OpenApiVersion.OPENAPI_3_0);

		assertEquals(new BigDecimal("0.5"), schema.getMinimum());
		assertNull(schema.getExclusiveMinimum());
	}

	@Test
	void lastMinimumWinsRegardlessOfStrength() throws NoSuchFieldException {
		for (OpenApiVersion version : OpenApiVersion.values()) {
			assertEquals(BigDecimal.ONE, applyValidations("orderedMinimum", version).getMinimum());
		}
	}

	@Test
	void sameMinimumKeepsExclusiveFlagInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = applyValidations("sameMinimum", OpenApiVersion.OPENAPI_3_0);

		assertEquals(BigDecimal.ZERO, schema.getMinimum());
		assertTrue(schema.getExclusiveMinimum());
	}

	@Test
	void minPreservesExplicitFalseInOpenApi30() throws NoSuchFieldException {
		Schema<?> schema = new NumberSchema();
		schema.setMinimum(BigDecimal.ONE);
		schema.setExclusiveMinimum(false);
		Min min = SchemaUtilsDecimalBoundsTest.class.getDeclaredField("minimum").getAnnotation(Min.class);
		SchemaUtils.applyValidationsToSchema(schema, List.of(min), OpenApiVersion.OPENAPI_3_0.getVersion());

		assertEquals(BigDecimal.valueOf(2), schema.getMinimum());
		assertEquals(Boolean.FALSE, schema.getExclusiveMinimum());
	}

	private Schema<?> applyValidations(String fieldName, OpenApiVersion version) throws NoSuchFieldException {
		List<Annotation> annotations = Arrays
			.asList(SchemaUtilsDecimalBoundsTest.class.getDeclaredField(fieldName).getAnnotations());
		Schema<?> schema = new NumberSchema();
		SchemaUtils.applyValidationsToSchema(schema, annotations, version.getVersion());
		return schema;
	}

}
