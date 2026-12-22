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

import io.modelcontextprotocol.modern.McpSchema.Tool;
import io.modelcontextprotocol.modern.server.feature.McpSyncTool;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * An application publishing one modern (2026-07-28) MCP tool, as Spring AI does for an
 * {@code @McpTool} method with {@code spring.ai.mcp.server.protocol=MODERN}.
 *
 * @author Mekki Amiri
 */
@SpringBootApplication
class ModernToolsApplication {

	@Bean
	List<McpSyncTool> modernTools() {
		Tool hello = new Tool("hello", null, "Says hello",
				Map.of("type", "object", "properties", Map.of("name", Map.of("type", "string"))), null, null, null,
				null);
		return List.of(McpSyncTool.of(hello, (ctx, request) -> {
			throw new IllegalStateException("not called from the dashboard");
		}));
	}

}
