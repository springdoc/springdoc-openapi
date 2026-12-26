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
 * Response DTO for MCP tool execution.
 *
 * @param success whether the execution was successful
 * @param result the result of the execution
 * @param error the error message if execution failed
 * @param durationMs the execution duration in milliseconds
 * @param httpStatusCode the HTTP response status code from the underlying API call
 * @param requiresApproval whether this response indicates that human approval is
 * required
 * @author bnasslahsen
 */
public record McpToolExecutionResponse(boolean success, String result, String error, long durationMs,
		int httpStatusCode, boolean requiresApproval) {

	/**
	 * Constructs a new McpToolExecutionResponse that does not require approval.
	 * @param success whether the execution was successful
	 * @param result the result
	 * @param error the error message
	 * @param durationMs the duration in milliseconds
	 * @param httpStatusCode the HTTP status code
	 */
	public McpToolExecutionResponse(boolean success, String result, String error, long durationMs,
			int httpStatusCode) {
		this(success, result, error, durationMs, httpStatusCode, false);
	}

}
