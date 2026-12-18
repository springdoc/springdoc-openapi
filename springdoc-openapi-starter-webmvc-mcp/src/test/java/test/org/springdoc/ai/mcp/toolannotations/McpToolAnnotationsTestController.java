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

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test controller with {@link McpToolAnnotations} annotations.
 *
 * @author bnasslahsen
 */
@RestController
public class McpToolAnnotationsTestController {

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
	 * Delete an item.
	 * @param id the item id
	 * @return confirmation
	 */
	@DeleteMapping("/items/{id}")
	@Operation(summary = "Delete an item", operationId = "deleteItem")
	@McpToolAnnotations(title = "Delete Item", destructiveHint = true, idempotentHint = true)
	public Map<String, String> deleteItem(@PathVariable String id) {
		return Map.of("deleted", id);
	}

	/**
	 * Create an item (annotations applied via customizer in tests).
	 * @param body the item payload
	 * @return the created item
	 */
	@PostMapping("/items")
	@Operation(summary = "Create an item", operationId = "createItem")
	public Map<String, String> createItem(@RequestBody Map<String, String> body) {
		return body;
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
