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

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the merge of the {@code springdoc.open-api.*} properties into the generated document.
 *
 * @author bnasslahsen
 */
class SpecPropertiesCustomizerTest {

	@Test
	void securitySchemePropertiesOverrideGeneratedScheme() {
		OpenAPI openApi = new OpenAPI().components(new Components()
				.addSchemas("User", new ObjectSchema())
				.addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer")));
		OpenAPI properties = new OpenAPI().components(new Components()
				.addSecuritySchemes("bearer", new SecurityScheme().description("JWT token").bearerFormat("JWT")));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		SecurityScheme scheme = openApi.getComponents().getSecuritySchemes().get("bearer");
		assertThat(scheme.getDescription()).isEqualTo("JWT token");
		assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
		assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
		assertThat(scheme.getScheme()).isEqualTo("bearer");
	}

	@Test
	void securitySchemeOnlyInPropertiesIsAdded() {
		OpenAPI openApi = new OpenAPI().components(new Components()
				.addSchemas("User", new ObjectSchema())
				.addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP)));
		OpenAPI properties = new OpenAPI().components(new Components()
				.addSecuritySchemes("apiKey", new SecurityScheme().type(SecurityScheme.Type.APIKEY).name("X-API-KEY")));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		assertThat(openApi.getComponents().getSecuritySchemes()).containsOnlyKeys("bearer", "apiKey");
	}

	@Test
	void generatedSecuritySchemesAreKeptWhenThereAreNoSchemas() {
		OpenAPI openApi = new OpenAPI().components(new Components()
				.addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP)));
		OpenAPI properties = new OpenAPI().components(new Components()
				.addSchemas("User", new ObjectSchema().description("A user")));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		assertThat(openApi.getComponents().getSecuritySchemes()).containsOnlyKeys("bearer");
		assertThat(openApi.getComponents().getSchemas()).containsOnlyKeys("User");
	}

	@Test
	void otherComponentsFromPropertiesAreAdded() {
		OpenAPI openApi = new OpenAPI().components(new Components()
				.addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP)));
		OpenAPI properties = new OpenAPI().components(new Components()
				.addResponses("NotFound", new ApiResponse().description("Not found")));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		assertThat(openApi.getComponents().getResponses()).containsOnlyKeys("NotFound");
		assertThat(openApi.getComponents().getSecuritySchemes()).containsOnlyKeys("bearer");
	}

	@Test
	void schemaPropertiesWithoutNestedPropertiesDoNotFail() {
		OpenAPI openApi = new OpenAPI().components(new Components()
				.addSchemas("User", new ObjectSchema().addProperty("name", new StringSchema())));
		OpenAPI properties = new OpenAPI().components(new Components()
				.addSchemas("User", new ObjectSchema().description("A user")));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		assertThat(openApi.getComponents().getSchemas().get("User").getDescription()).isEqualTo("A user");
	}

	@Test
	void infoPropertiesWithoutLicenseOrContactKeepGeneratedOnes() {
		OpenAPI openApi = new OpenAPI().info(new Info().title("Generated")
				.license(new License().name("Apache 2.0"))
				.contact(new Contact().name("Team")));
		OpenAPI properties = new OpenAPI().info(new Info().title("From properties"));

		new SpecPropertiesCustomizer(properties).customise(openApi);

		assertThat(openApi.getInfo().getTitle()).isEqualTo("From properties");
		assertThat(openApi.getInfo().getLicense().getName()).isEqualTo("Apache 2.0");
		assertThat(openApi.getInfo().getContact().getName()).isEqualTo("Team");
	}

}
