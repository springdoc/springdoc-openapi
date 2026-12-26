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
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;

import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An annotation that only shares its simple name with a Bean Validation constraint is ignored.
 *
 * @author bnasslahsen
 */
class SchemaUtilsForeignConstraintTest {

	@Test
	void annotationWithTheSameSimpleNameIsIgnored() throws NoSuchMethodException {
		Annotation size = SchemaUtilsForeignConstraintTest.class.getDeclaredMethod("sized", String.class)
				.getParameterAnnotations()[0][0];
		Schema<?> schema = new StringSchema();

		SchemaUtils.applyValidationsToSchema(schema, List.of(size), OpenApiVersion.OPENAPI_3_1.getVersion());

		assertThat(schema.getMaxLength()).isNull();
		assertThat(SchemaUtils.hasValidationConstraints(List.of(size))).isFalse();
	}

	private void sized(@Size(max = 5) String value) {
	}

	@Retention(RetentionPolicy.RUNTIME)
	@interface Size {

		int max();

	}

}
