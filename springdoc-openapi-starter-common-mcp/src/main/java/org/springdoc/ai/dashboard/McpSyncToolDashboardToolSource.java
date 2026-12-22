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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import io.modelcontextprotocol.modern.McpSchema.Tool;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;

/**
 * Dashboard tool source for the tools of an MCP server using the 2026-07-28 (modern)
 * protocol, read from the {@link McpSyncTool} beans published by Spring AI.
 *
 * <p>
 * The tools are listed with their name, description and input schema. Executing them from
 * the dashboard is not supported yet: their handler needs a request context that only the
 * MCP transport can create.
 *
 * @author Mekki Amiri
 */
public class McpSyncToolDashboardToolSource implements McpDashboardToolSource {

	/**
	 * The message returned when a modern tool is executed from the dashboard.
	 */
	static final String EXECUTION_NOT_SUPPORTED = "Executing tools of a modern (2026-07-28) MCP server from the dashboard is not supported yet";

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private final Map<String, Tool> toolsByName = new LinkedHashMap<>();

	/**
	 * Creates a tool source from the {@link McpSyncTool} lists of the application
	 * context.
	 * @param tools the modern sync tool lists
	 */
	public McpSyncToolDashboardToolSource(List<List<McpSyncTool>> tools) {
		for (List<McpSyncTool> toolList : tools) {
			for (McpSyncTool tool : toolList) {
				this.toolsByName.putIfAbsent(tool.definition().name(), tool.definition());
			}
		}
	}

	@Override
	public List<McpToolInfo> getToolInfos() {
		List<McpToolInfo> infos = new ArrayList<>();
		for (Tool tool : this.toolsByName.values()) {
			infos.add(new McpToolInfo(tool.name(), tool.description(), toJson(tool.inputSchema()), null, null,
					"mcp-tools"));
		}
		return infos;
	}

	@Override
	public McpToolExecutionResponse executeTool(String toolName, String arguments, Map<String, String> extraHeaders) {
		if (!this.toolsByName.containsKey(toolName)) {
			return null;
		}
		return new McpToolExecutionResponse(false, null, EXECUTION_NOT_SUPPORTED, 0, 0);
	}

	private static String toJson(Map<String, Object> schema) {
		if (schema == null || schema.isEmpty()) {
			return "{}";
		}
		try {
			return OBJECT_MAPPER.writeValueAsString(schema);
		}
		catch (JacksonException ex) {
			return "{}";
		}
	}

}
