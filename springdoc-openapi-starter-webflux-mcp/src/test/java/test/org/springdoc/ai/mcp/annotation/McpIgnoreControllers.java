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

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.ai.annotations.McpIgnore;
import org.springdoc.ai.annotations.McpToolDescription;
import reactor.core.publisher.Mono;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test controllers with same-named handler methods, one of them ignored for MCP
 * exposure, verifying that exclusion is keyed by endpoint rather than operationId.
 *
 * @author Vansham Aggarwal
 */
@RestController
@McpIgnore
class McpIgnoredItemsController {

	/**
	 * Update an ignored item.
	 * @param id the item id
	 * @return the item
	 */
	@PutMapping("/ignored-items/{id}")
	@Operation(summary = "Update an ignored item")
	public Mono<Map<String, String>> update(@PathVariable String id) {
		return Mono.just(Map.of("id", id, "kind", "ignored"));
	}

}

@RestController
class McpVisibleItemsController {

	/**
	 * Update a visible item.
	 * @param id the item id
	 * @return the item
	 */
	@PutMapping("/visible-items/{id}")
	@Operation(summary = "Update a visible item")
	public Mono<Map<String, String>> update(@PathVariable String id) {
		return Mono.just(Map.of("id", id, "kind", "visible"));
	}

}

@RestController
class McpFirstPingController {

	/**
	 * Ping the first service.
	 * @return the ping result
	 */
	@GetMapping("/first-ping")
	@Operation(summary = "Ping the first service")
	@McpToolDescription(value = "Ping the first service through MCP", name = "firstPing")
	public Mono<Map<String, String>> ping() {
		return Mono.just(Map.of("kind", "first"));
	}

}

@RestController
class McpSecondPingController {

	/**
	 * Ping the second service.
	 * @return the ping result
	 */
	@GetMapping("/second-ping")
	@Operation(summary = "Ping the second service")
	@McpToolDescription(value = "Ping the second service through MCP", name = "secondPing")
	public Mono<Map<String, String>> ping() {
		return Mono.just(Map.of("kind", "second"));
	}

}
