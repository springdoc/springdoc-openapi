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

/**
 * DTO representing an MCP tool for the dashboard.
 *
 * @param name the tool name (operationId)
 * @param description the tool description
 * @param inputSchema the JSON Schema for the tool input
 * @param httpMethod the HTTP method
 * @param path the API path
 * @param group the tool group (e.g. OpenAPI tag name or "mcp-tools")
 * @param safe whether this tool uses a safe (read-only) HTTP method (GET, HEAD, OPTIONS)
 * @param requiresApproval whether this tool requires human approval before execution
 * @author bnasslahsen
 */
public record McpToolInfo(String name, String description, String inputSchema, String httpMethod, String path,
		String group, boolean safe, boolean requiresApproval) {

	/**
	 * Constructs a new McpToolInfo that is neither safe nor requires approval.
	 * @param name the tool name
	 * @param description the description
	 * @param inputSchema the input schema
	 * @param httpMethod the HTTP method
	 * @param path the API path
	 * @param group the tool group
	 */
	public McpToolInfo(String name, String description, String inputSchema, String httpMethod, String path,
			String group) {
		this(name, description, inputSchema, httpMethod, path, group, false, false);
	}

}
