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

package org.springdoc.ai.configuration;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpStatelessServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import org.junit.jupiter.api.Test;
import org.springdoc.ai.annotations.McpToolAnnotations;
import org.springdoc.ai.customizers.McpToolDefinitionContext;
import org.springdoc.ai.customizers.McpToolDescriptionCustomizer;
import org.springdoc.ai.mcp.OpenApiToolCallback;

import org.springframework.web.method.HandlerMethod;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link McpToolAnnotations}, {@link McpToolDescriptionCustomizer} tool
 * annotation mapping, and MCP server tool specification propagation.
 *
 * @author Aschenbath
 */
class McpToolAnnotationsTest {

	static class SampleController {

		@io.swagger.v3.oas.annotations.Operation(operationId = "readOrders")
		@McpToolAnnotations(title = "Read Orders", readOnlyHint = true, destructiveHint = false,
				idempotentHint = true, openWorldHint = false)
		public String listOrders() {
			return "ok";
		}

		@McpToolAnnotations(readOnlyHint = true)
		public String defaultTitleOperation() {
			return "ok";
		}

		public String plainOperation() {
			return "ok";
		}

	}

	@Test
	void customizerMapsMcpToolAnnotationsToContext() throws Exception {
		SampleController controller = new SampleController();
		Method listOrders = SampleController.class.getMethod("listOrders");
		Method defaultTitle = SampleController.class.getMethod("defaultTitleOperation");
		Method plain = SampleController.class.getMethod("plainOperation");

		McpToolDescriptionCustomizer customizer = new McpToolDescriptionCustomizer(List.of(
				new McpToolDescriptionCustomizer.HandlerEndpoint(Set.of("/orders"), Set.of("GET"),
						new HandlerMethod(controller, listOrders)),
				new McpToolDescriptionCustomizer.HandlerEndpoint(Set.of("/default"), Set.of("GET"),
						new HandlerMethod(controller, defaultTitle)),
				new McpToolDescriptionCustomizer.HandlerEndpoint(Set.of("/plain"), Set.of("GET"),
						new HandlerMethod(controller, plain))));

		Operation readOp = new Operation().operationId("readOrders");
		McpToolDefinitionContext readContext = new McpToolDefinitionContext("read_orders", "Read orders", "{}");
		customizer.customize(readContext, "/orders", HttpMethod.GET, readOp);

		assertThat(readContext.getAnnotations()).isNotNull();
		assertThat(readContext.getAnnotations().title()).isEqualTo("Read Orders");
		assertThat(readContext.getAnnotations().readOnlyHint()).isTrue();
		assertThat(readContext.getAnnotations().destructiveHint()).isFalse();
		assertThat(readContext.getAnnotations().idempotentHint()).isTrue();
		assertThat(readContext.getAnnotations().openWorldHint()).isFalse();

		Operation defaultTitleOp = new Operation().operationId("defaultTitleOperation");
		McpToolDefinitionContext defaultTitleContext = new McpToolDefinitionContext("default_title_operation",
				"Default title", "{}");
		customizer.customize(defaultTitleContext, "/default", HttpMethod.GET, defaultTitleOp);

		assertThat(defaultTitleContext.getAnnotations()).isNotNull();
		assertThat(defaultTitleContext.getAnnotations().title()).isNull();
		assertThat(defaultTitleContext.getAnnotations().readOnlyHint()).isTrue();
		assertThat(defaultTitleContext.getAnnotations().destructiveHint()).isTrue();
		assertThat(defaultTitleContext.getAnnotations().idempotentHint()).isFalse();
		assertThat(defaultTitleContext.getAnnotations().openWorldHint()).isTrue();

		Operation plainOp = new Operation().operationId("plainOperation");
		McpToolDefinitionContext plainContext = new McpToolDefinitionContext("plain_operation", "Plain", "{}");
		customizer.customize(plainContext, "/plain", HttpMethod.GET, plainOp);

		assertThat(plainContext.getAnnotations()).isNull();
	}

	@Test
	void syncAndStatelessToolSpecificationsPropagateToolAnnotations() {
		Operation operation = new Operation().operationId("deleteOrder");
		McpToolDefinitionContext context = OpenApiToolCallback.buildDefaultContext("/orders/{id}", HttpMethod.DELETE,
				operation, null);
		McpSchema.ToolAnnotations expected = McpSchema.ToolAnnotations.builder()
			.title("Delete Order")
			.readOnlyHint(false)
			.destructiveHint(true)
			.idempotentHint(true)
			.openWorldHint(false)
			.build();
		context.setAnnotations(expected);

		OpenApiToolCallback callback = new OpenApiToolCallback(context, "/orders/{id}", HttpMethod.DELETE, operation,
				null, "http://localhost:8080");

		McpServerFeatures.SyncToolSpecification syncSpec = SpringDocAiAutoConfiguration.McpDeferredToolRegistration
			.toSyncToolSpecification(callback);
		assertThat(syncSpec.tool().name()).isEqualTo("delete_order");
		assertThat(syncSpec.tool().title()).isEqualTo("Delete Order");
		assertThat(syncSpec.tool().annotations()).isEqualTo(expected);

		McpStatelessServerFeatures.SyncToolSpecification statelessSpec = SpringDocAiAutoConfiguration.McpDeferredToolRegistration
			.toStatelessSyncToolSpecification(callback);
		assertThat(statelessSpec.tool().name()).isEqualTo("delete_order");
		assertThat(statelessSpec.tool().title()).isEqualTo("Delete Order");
		assertThat(statelessSpec.tool().annotations()).isEqualTo(expected);
	}

	@Test
	void toolSpecificationsWithoutAnnotationsLeaveAnnotationsNull() {
		Operation operation = new Operation().operationId("getHealth");
		OpenApiToolCallback callback = new OpenApiToolCallback("/health", HttpMethod.GET, operation, null,
				"http://localhost:8080");

		McpServerFeatures.SyncToolSpecification syncSpec = SpringDocAiAutoConfiguration.McpDeferredToolRegistration
			.toSyncToolSpecification(callback);
		assertThat(syncSpec.tool().annotations()).isNull();

		McpStatelessServerFeatures.SyncToolSpecification statelessSpec = SpringDocAiAutoConfiguration.McpDeferredToolRegistration
			.toStatelessSyncToolSpecification(callback);
		assertThat(statelessSpec.tool().annotations()).isNull();
	}

}
