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

package test.org.springdoc.ai.mcp.toolannotations;

import java.util.Map;
import java.util.stream.Collectors;

import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springdoc.ai.customizers.McpToolCustomizer;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Tests that {@link org.springdoc.ai.annotations.McpToolAnnotations} and
 * {@link McpToolCustomizer} annotations are propagated to the {@link McpSyncServer} tool
 * specifications in a WebMvc context.
 *
 * @author bnasslahsen
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = { "springdoc.ai.mcp.enabled=true", "springdoc.ai.mcp.init-timeout-seconds=30",
		"springdoc.pre-loading-enabled=true", "spring.main.lazy-initialization=false" })
class McpToolAnnotationsTest {

	/**
	 * The mocked MCP sync server.
	 */
	@MockitoBean
	private McpSyncServer mcpServer;

	/**
	 * The test application with a customizer that sets and overrides tool annotations.
	 */
	@SpringBootApplication
	static class TestApp {

		/**
		 * Registers a customizer that sets annotations on {@code createItem} and
		 * overrides {@code deleteItem}.
		 * @return the MCP tool customizer
		 */
		@Bean
		McpToolCustomizer annotationsCustomizer() {
			return (context, path, method, operation) -> {
				if ("createItem".equals(operation.getOperationId())) {
					context.setAnnotations(McpSchema.ToolAnnotations.builder()
						.title("Create Item")
						.readOnlyHint(false)
						.destructiveHint(false)
						.idempotentHint(false)
						.openWorldHint(false)
						.build());
				}
				else if ("deleteItem".equals(operation.getOperationId())) {
					context.setAnnotations(McpSchema.ToolAnnotations.builder()
						.title("Remove Item")
						.readOnlyHint(false)
						.destructiveHint(true)
						.idempotentHint(false)
						.openWorldHint(false)
						.build());
				}
				return context;
			};
		}

	}

	/**
	 * Verifies that annotations from {@code @McpToolAnnotations} and
	 * {@code McpToolCustomizer} reach {@code McpSyncServer#addTool}.
	 */
	@Test
	void toolAnnotationsPropagatedToMcpSyncServer() {
		ArgumentCaptor<McpServerFeatures.SyncToolSpecification> captor = ArgumentCaptor
			.forClass(McpServerFeatures.SyncToolSpecification.class);
		verify(mcpServer, times(4)).addTool(captor.capture());

		Map<String, McpSchema.Tool> toolsByName = captor.getAllValues()
			.stream()
			.map(McpServerFeatures.SyncToolSpecification::tool)
			.collect(Collectors.toMap(McpSchema.Tool::name, t -> t));

		// Annotated via @McpToolAnnotations
		McpSchema.Tool listItems = toolsByName.get("list_items");
		assertThat(listItems).isNotNull();
		assertThat(listItems.title()).isEqualTo("List Items");
		assertThat(listItems.annotations()).isNotNull();
		assertThat(listItems.annotations().title()).isEqualTo("List Items");
		assertThat(listItems.annotations().readOnlyHint()).isTrue();
		assertThat(listItems.annotations().destructiveHint()).isFalse();
		assertThat(listItems.annotations().idempotentHint()).isTrue();
		assertThat(listItems.annotations().openWorldHint()).isFalse();

		// Annotated via @McpToolAnnotations, then overridden by user McpToolCustomizer
		McpSchema.Tool deleteItem = toolsByName.get("delete_item");
		assertThat(deleteItem).isNotNull();
		assertThat(deleteItem.title()).isEqualTo("Remove Item");
		assertThat(deleteItem.annotations()).isNotNull();
		assertThat(deleteItem.annotations().title()).isEqualTo("Remove Item");
		assertThat(deleteItem.annotations().destructiveHint()).isTrue();
		assertThat(deleteItem.annotations().idempotentHint()).isFalse();

		// Set programmatically by McpToolCustomizer without controller annotation
		McpSchema.Tool createItem = toolsByName.get("create_item");
		assertThat(createItem).isNotNull();
		assertThat(createItem.title()).isEqualTo("Create Item");
		assertThat(createItem.annotations()).isNotNull();
		assertThat(createItem.annotations().readOnlyHint()).isFalse();
		assertThat(createItem.annotations().destructiveHint()).isFalse();
		assertThat(createItem.annotations().openWorldHint()).isFalse();

		// Unannotated endpoint keeps null annotations
		McpSchema.Tool healthCheck = toolsByName.get("health_check");
		assertThat(healthCheck).isNotNull();
		assertThat(healthCheck.annotations()).isNull();
	}

}
