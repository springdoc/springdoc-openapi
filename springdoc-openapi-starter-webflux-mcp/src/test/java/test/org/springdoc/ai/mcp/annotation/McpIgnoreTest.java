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

package test.org.springdoc.ai.mcp.annotation;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springdoc.ai.mcp.OpenApiMcpToolCallbackProvider;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that {@link org.springdoc.ai.annotations.McpIgnore} exclusion and
 * {@link org.springdoc.ai.annotations.McpToolDescription} annotations are keyed by
 * endpoint, so same-named handler methods in different controllers do not interfere
 * when their operationIds are disambiguated.
 *
 * @author Vansham Aggarwal
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = { "springdoc.ai.mcp.enabled=true", "springdoc.ai.mcp.init-timeout-seconds=30",
		"springdoc.pre-loading-enabled=true", "spring.main.lazy-initialization=false" })
class McpIgnoreTest {

	/**
	 * The tool callback provider.
	 */
	@Autowired
	private OpenApiMcpToolCallbackProvider toolCallbackProvider;

	/**
	 * The test application.
	 */
	@SpringBootApplication
	static class TestApp {

	}

	/**
	 * Verifies that the ignored same-named operation is excluded while the visible
	 * one stays exposed, whichever of them received the disambiguated operationId.
	 */
	@Test
	void ignoredSameNamedOperationIsExcludedAndVisibleOneStays() {
		List<ToolCallback> updateTools = Arrays.stream(toolCallbackProvider.getToolCallbacks())
			.filter(tc -> tc.getToolDefinition().name().startsWith("update"))
			.toList();

		assertThat(updateTools).hasSize(1);
		assertThat(updateTools.get(0).getToolDefinition().description()).contains("visible");
	}

	/**
	 * Verifies that same-named handler methods keep their own tool descriptions.
	 */
	@Test
	void sameNamedOperationsKeepTheirOwnDescriptions() {
		Map<String, ToolCallback> toolMap = Arrays.stream(toolCallbackProvider.getToolCallbacks())
			.collect(Collectors.toMap(tc -> tc.getToolDefinition().name(), tc -> tc));

		assertThat(toolMap.get("firstPing").getToolDefinition().description())
			.isEqualTo("Ping the first service through MCP");
		assertThat(toolMap.get("secondPing").getToolDefinition().description())
			.isEqualTo("Ping the second service through MCP");
	}

}
