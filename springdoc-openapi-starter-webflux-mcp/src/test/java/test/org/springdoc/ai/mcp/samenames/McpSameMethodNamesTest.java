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
package test.org.springdoc.ai.mcp.samenames;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springdoc.ai.mcp.OpenApiMcpToolCallbackProvider;
import org.springdoc.ai.mcp.OpenApiToolCallback;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The MCP annotations of a handler method apply to its own operations only, even when
 * several controllers use the same method names and springdoc makes their operationIds
 * unique with a suffix, on WebFlux.
 *
 * @author bnasslahsen
 * @see <a href="https://github.com/springdoc/springdoc-openapi/issues/3493">#3493</a>
 * @see <a href="https://github.com/springdoc/springdoc-openapi/issues/3494">#3494</a>
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = { "springdoc.ai.mcp.enabled=true", "springdoc.ai.mcp.init-timeout-seconds=30",
		"springdoc.pre-loading-enabled=true", "spring.main.lazy-initialization=false" })
class McpSameMethodNamesTest {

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
	 * Returns the tools keyed by HTTP method and path.
	 * @return the tools
	 */
	private Map<String, OpenApiToolCallback> toolsByEndpoint() {
		return Arrays.stream(toolCallbackProvider.getToolCallbacks())
			.map(OpenApiToolCallback.class::cast)
			.collect(Collectors.toMap(tool -> tool.getMethod() + " " + tool.getPath(), tool -> tool));
	}

	/**
	 * The operations of a controller annotated with {@code @McpIgnore} are not exposed,
	 * although their operationIds get a suffix.
	 */
	@Test
	void ignoredControllerIsNotExposed() {
		assertThat(toolsByEndpoint()).doesNotContainKeys("PATCH /api/sessions/{id}", "DELETE /api/sessions/{id}");
	}

	/**
	 * The operations of other controllers with the same method names stay exposed.
	 */
	@Test
	void sameNamedOperationsOfOtherControllersAreExposed() {
		assertThat(toolsByEndpoint()).containsKeys("PUT /api/notes/{id}", "DELETE /api/notes/{id}",
				"PUT /api/tasks/{id}");
	}

	/**
	 * The description and the tool annotations of a method apply to its own operation
	 * only.
	 */
	@Test
	void descriptionAndToolAnnotationsApplyToTheirOwnOperation() {
		Map<String, OpenApiToolCallback> tools = toolsByEndpoint();
		OpenApiToolCallback task = tools.get("PUT /api/tasks/{id}");
		assertThat(task.getToolDefinition().description()).isEqualTo("Updates the task with the given id");
		assertThat(task.getToolAnnotations()).isNotNull();
		assertThat(task.getToolAnnotations().title()).isEqualTo("Update task");
		assertThat(task.getToolAnnotations().idempotentHint()).isTrue();

		OpenApiToolCallback note = tools.get("PUT /api/notes/{id}");
		assertThat(note.getToolDefinition().description()).isNotEqualTo("Updates the task with the given id");
		assertThat(note.getToolAnnotations()).isNull();
	}

}
