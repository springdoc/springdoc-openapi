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


package org.springdoc.ai.dashboard;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that the dashboard DTOs keep the JSON shape expected by the dashboard UI.
 *
 * @author bnasslahsen
 */
class McpDashboardDtoJsonTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void toolInfoJson() {
		McpToolInfo info = new McpToolInfo("listPets", "List pets", "{}", "GET", "/pets", "pets", true, false);
		assertThat(jsonMapper.readTree(jsonMapper.writeValueAsString(info))).isEqualTo(jsonMapper.readTree(
				"{\"name\":\"listPets\",\"description\":\"List pets\",\"inputSchema\":\"{}\",\"httpMethod\":\"GET\","
						+ "\"path\":\"/pets\",\"group\":\"pets\",\"safe\":true,\"requiresApproval\":false}"));
	}

	@Test
	void executionResponseJson() {
		McpToolExecutionResponse response = new McpToolExecutionResponse(false, null, "denied", 12, 0, true);
		assertThat(jsonMapper.readTree(jsonMapper.writeValueAsString(response))).isEqualTo(jsonMapper.readTree(
				"{\"success\":false,\"result\":null,\"error\":\"denied\",\"durationMs\":12,\"httpStatusCode\":0,"
						+ "\"requiresApproval\":true}"));
	}

	@Test
	void executionRequestJson() {
		McpToolExecutionRequest request = jsonMapper.readValue("{\"toolName\":\"listPets\",\"arguments\":\"{}\"}",
				McpToolExecutionRequest.class);
		assertThat(request.getToolName()).isEqualTo("listPets");
		assertThat(request.getArguments()).isEqualTo("{}");
		assertThat(request.isApproved()).isFalse();
		assertThat(jsonMapper.readValue("{\"toolName\":\"t\",\"arguments\":\"{}\",\"approved\":true}",
				McpToolExecutionRequest.class)
			.isApproved()).isTrue();
	}

}
