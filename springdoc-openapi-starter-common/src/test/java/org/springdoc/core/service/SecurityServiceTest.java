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

package org.springdoc.core.service;

import java.util.Locale;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.utils.PropertyResolverUtils;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.StaticMessageSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the conversion of {@link SecurityScheme} annotations.
 *
 * @author bnasslahsen
 */
class SecurityServiceTest {

	private final SecurityService securityService = new SecurityService(
			new PropertyResolverUtils(new DefaultListableBeanFactory(), new StaticMessageSource(), new SpringDocConfigProperties()));

	@Test
	void namedSchemeWithoutTypeDoesNotFail() {
		SecuritySchemePair pair = securityService.getSecurityScheme(Referenced.class.getAnnotation(SecurityScheme.class), Locale.ENGLISH).orElseThrow();

		assertThat(pair.key()).isEqualTo("bearer");
		assertThat(pair.securityScheme().get$ref()).isEqualTo("#/components/securitySchemes/shared");
		assertThat(pair.securityScheme().getName()).isNull();
	}

	@Test
	void apiKeySchemeKeepsItsName() {
		SecuritySchemePair pair = securityService.getSecurityScheme(ApiKey.class.getAnnotation(SecurityScheme.class), Locale.ENGLISH).orElseThrow();

		assertThat(pair.securityScheme().getName()).isEqualTo("X-API-KEY");
	}

	@SecurityScheme(name = "bearer", type = SecuritySchemeType.DEFAULT, ref = "#/components/securitySchemes/shared")
	static class Referenced {
	}

	@SecurityScheme(name = "X-API-KEY", type = SecuritySchemeType.APIKEY)
	static class ApiKey {
	}

}
