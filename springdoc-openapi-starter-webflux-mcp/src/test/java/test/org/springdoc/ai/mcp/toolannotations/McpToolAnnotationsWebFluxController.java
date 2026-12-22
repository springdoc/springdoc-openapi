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

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.ai.annotations.McpToolAnnotations;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test WebFlux controller with {@link McpToolAnnotations} annotations.
 *
 * @author bnasslahsen
 */
@RestController
public class McpToolAnnotationsWebFluxController {

	/**
	 * List all items.
	 * @return the items
	 */
	@GetMapping("/items")
	@Operation(summary = "List all items", operationId = "listItems")
	@McpToolAnnotations(title = "List Items", readOnlyHint = true, destructiveHint = false, idempotentHint = true,
			openWorldHint = false)
	public List<Map<String, String>> listItems() {
		return List.of(Map.of("id", "1"));
	}

	/**
	 * Health check with no annotations.
	 * @return status
	 */
	@GetMapping("/health")
	@Operation(summary = "Health check", operationId = "healthCheck")
	public Map<String, String> healthCheck() {
		return Map.of("status", "ok");
	}

}
