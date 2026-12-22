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

package test.org.springdoc.ai.mcp.dashboard.modern;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springdoc.ai.dashboard.McpDashboardToolSource;
import org.springdoc.ai.dashboard.McpSyncToolDashboardToolSource;
import org.springdoc.ai.dashboard.McpToolExecutionResponse;
import org.springdoc.ai.dashboard.McpToolInfo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The MCP dashboard lists the tools of a Spring AI server using the 2026-07-28 (modern)
 * protocol.
 *
 * @author Mekki Amiri
 */
@SpringBootTest(classes = ModernToolsApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "springdoc.ai.mcp.enabled=true", "springdoc.ai.mcp.dashboard-enabled=true" })
class McpDashboardModernToolsTest {

	@Autowired
	private List<McpDashboardToolSource> toolSources;

	@Test
	void listsTheAnnotatedToolsOfAModernServer() {
		List<String> names = toolSources.stream()
			.flatMap(source -> source.getToolInfos().stream())
			.map(McpToolInfo::getName)
			.toList();

		assertThat(names).contains("hello");
	}

	@Test
	void explainsThatModernToolsCannotBeExecutedFromTheDashboardYet() {
		McpSyncToolDashboardToolSource source = toolSources.stream()
			.filter(McpSyncToolDashboardToolSource.class::isInstance)
			.map(McpSyncToolDashboardToolSource.class::cast)
			.findFirst()
			.orElseThrow();

		McpToolExecutionResponse response = source.executeTool("hello", "{\"name\":\"Ada\"}", Map.of());

		assertThat(response.isSuccess()).isFalse();
		assertThat(response.getError()).contains("not supported yet");
		assertThat(source.executeTool("unknown", "{}", Map.of())).isNull();
	}

}
