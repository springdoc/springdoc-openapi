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

package org.springdoc.ai.configuration;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.ai.customizers.McpToolCustomizer;
import org.springdoc.ai.mcp.McpAuditLogger;
import org.springdoc.ai.mcp.McpCommunityToolAuditAspect;
import org.springdoc.ai.mcp.McpNativeToolAuditAspect;
import org.springdoc.ai.mcp.OpenApiMcpToolCallbackProvider;
import org.springdoc.ai.mcp.OpenApiToolCallback;
import org.springdoc.ai.properties.SpringDocAiProperties;
import org.springdoc.api.AbstractMultipleOpenApiResource;
import org.springdoc.api.AbstractOpenApiResource;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.service.OpenAPIService;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;

import static org.springdoc.ai.properties.SpringDocAiProperties.SPRINGDOC_MCP_ENABLED;
import static org.springdoc.core.utils.Constants.DEFAULT_GROUP_NAME;

/**
 * Auto-configuration for springdoc OpenAPI AI (MCP) integration.
 * <p>
 * The MCP surface is <strong>opt-in</strong>: nothing is registered unless
 * {@code springdoc.ai.mcp.enabled=true} is set explicitly. Adding an MCP starter to the
 * classpath alone never exposes {@code /mcp} or the MCP dashboard.
 *
 * @author bnasslahsen
 */
@Lazy(false)
@AutoConfiguration(after = SpringDocConfiguration.class)
@ConditionalOnProperty(name = "springdoc.ai.mcp.enabled", matchIfMissing = false)
@ConditionalOnBean(SpringDocConfiguration.class)
public class SpringDocAiAutoConfiguration {

	/**
	 * Registers the audit aspect for Spring AI {@code @Tool}-annotated methods.
	 * @return the audit aspect
	 */
	@Bean
	@ConditionalOnMissingBean
	McpNativeToolAuditAspect mcpNativeToolAuditAspect() {
		return new McpNativeToolAuditAspect();
	}

	/**
	 * Registers the audit aspect for Spring AI {@code @McpTool}-annotated methods. Only
	 * active when the {@code org.springframework.ai.mcp.annotation.McpTool} class is on the
	 * classpath.
	 * @return the audit aspect
	 */
	@Bean
	@ConditionalOnMissingBean
	@ConditionalOnClass(name = "org.springframework.ai.mcp.annotation.McpTool")
	McpCommunityToolAuditAspect mcpCommunityToolAuditAspect() {
		return new McpCommunityToolAuditAspect();
	}

	/**
	 * Applies the audit redaction setting to the static {@link McpAuditLogger}, so that both
	 * the audit logger and the dashboard event store receive already-masked events.
	 * @param aiProperties the AI properties
	 * @return an initializing bean that configures the audit logger
	 */
	@Bean
	InitializingBean springDocMcpAuditConfigurer(SpringDocAiProperties aiProperties) {
		return () -> McpAuditLogger.setRedactionEnabled(aiProperties.getAudit().isRedact());
	}

	/**
	 * Creates the OpenAPI MCP tool callback provider bean.
	 * @param openAPIService the OpenAPI service
	 * @param springDocConfigProperties the springdoc config properties
	 * @param aiProperties the AI properties
	 * @param mcpToolCustomizers the MCP tool customizers
	 * @param environment the Spring environment
	 * @return the tool callback provider
	 */
	@Bean
	@ConditionalOnMissingBean
	OpenApiMcpToolCallbackProvider openApiMcpToolCallbackProvider(OpenAPIService openAPIService,
			SpringDocConfigProperties springDocConfigProperties, SpringDocAiProperties aiProperties,
			Optional<List<McpToolCustomizer>> mcpToolCustomizers, Environment environment) {
		return new OpenApiMcpToolCallbackProvider(openAPIService, springDocConfigProperties, aiProperties,
				mcpToolCustomizers, environment);
	}

	/**
	 * Creates the startup notice for the MCP AI integration. Since the integration is
	 * opt-in, reaching this point means the integrator asked for it explicitly; the notice
	 * therefore recalls that the exposed endpoints carry no authentication of their own.
	 * @param aiProperties the AI properties
	 * @return the MCP startup notice
	 */
	@Bean
	@ConditionalOnMissingBean(name = "springDocMcpInitializer")
	@Lazy(false)
	McpStartupNotice springDocMcpInitializer(SpringDocAiProperties aiProperties) {
		return new McpStartupNotice(aiProperties);
	}

	/**
	 * Logs, once the application is ready, that the MCP surface is active and must be
	 * secured by the host application.
	 *
	 * @author bnasslahsen
	 */
	static class McpStartupNotice {

		/**
		 * The logger.
		 */
		private static final Logger LOGGER = LoggerFactory.getLogger(McpStartupNotice.class);

		/**
		 * The AI properties.
		 */
		private final SpringDocAiProperties aiProperties;

		/**
		 * Instantiates a new MCP startup notice.
		 * @param aiProperties the AI properties
		 */
		McpStartupNotice(SpringDocAiProperties aiProperties) {
			this.aiProperties = aiProperties;
		}

		/**
		 * Emits the notice.
		 */
		@EventListener(ApplicationReadyEvent.class)
		@Order(0)
		public void init() {
			LOGGER.warn(
					"SpringDoc MCP is enabled ({}=true) and exposes {}{}. These endpoints provide no "
							+ "authentication or authorization of their own and must be secured by the application.",
					SPRINGDOC_MCP_ENABLED, aiProperties.getMcpEndpoint(),
					aiProperties.isDashboardEnabled() ? " and /api/mcp-admin/**" : "");
		}

	}

	/**
	 * Deferred MCP tool registration. Runs after all singleton beans are created
	 * (including the MCP server), waits for the OpenAPI specification to become available
	 * in the cache, and dynamically registers tools with the {@code McpSyncServer}, or with the
	 * {@code McpStatelessSyncServer} of the STATELESS protocol.
	 * <p>
	 * This avoids a startup deadlock: during bean creation, the pre-loading background
	 * thread is blocked by the singleton lock held by the main thread. Once all singletons
	 * are instantiated, the lock is released and the pre-loading thread completes
	 * immediately.
	 *
	 * @author bnasslahsen
	 */
	@Configuration(proxyBeanMethods = false)
	@ConditionalOnClass(name = { "io.modelcontextprotocol.server.McpSyncServer",
			"org.springframework.ai.mcp.McpToolUtils" })
	static class McpDeferredToolRegistration {

		/**
		 * The logger.
		 */
		private static final Logger LOGGER = LoggerFactory.getLogger(McpDeferredToolRegistration.class);

		/**
		 * The polling interval in milliseconds when waiting for the OpenAPI spec.
		 */
		private static final long POLL_INTERVAL_MS = 500;

		/**
		 * Registers MCP tools after all singletons are instantiated.
		 * @param toolCallbackProvider the tool callback provider
		 * @param openAPIService the OpenAPI service
		 * @param openApiResources the springdoc OpenAPI resources
		 * @param multipleOpenApiResources the springdoc OpenAPI resources of the API groups
		 * @param aiProperties the AI properties
		 * @param applicationContext the application context
		 * @return the smart initializing singleton
		 */
		@Bean
		SmartInitializingSingleton openApiMcpDeferredToolRegistrar(
				OpenApiMcpToolCallbackProvider toolCallbackProvider, OpenAPIService openAPIService,
				ObjectProvider<AbstractOpenApiResource> openApiResources,
				ObjectProvider<AbstractMultipleOpenApiResource<?>> multipleOpenApiResources,
				SpringDocAiProperties aiProperties, ApplicationContext applicationContext) {
			return () -> {
				// the resource of the default group builds the specification in its own
				// OpenAPIService, which is a different instance with grouped API docs or a
				// disabled cache, so read it from that resource when it exists
				AbstractOpenApiResource defaultOpenApiResource = openApiResources.orderedStream()
					.filter(openApiResource -> DEFAULT_GROUP_NAME.equals(openApiResource.getGroupName()))
					.findFirst()
					.orElse(null);
				// without the default API docs, expose the operations of every API group
				List<AbstractOpenApiResource> groupedOpenApiResources = (defaultOpenApiResource != null) ? List.of()
						: multipleOpenApiResources.orderedStream()
							.flatMap(multipleOpenApiResource -> multipleOpenApiResource.getGroupedOpenApiResources().stream())
							.map(AbstractOpenApiResource.class::cast)
							.toList();
				ToolCallback[] tools;
				if (defaultOpenApiResource != null || !groupedOpenApiResources.isEmpty()) {
					try {
						tools = (defaultOpenApiResource != null)
								? toolCallbackProvider
									.initToolCallbacks(defaultOpenApiResource.getOpenApiDocument(Locale.getDefault()))
								: toolCallbackProvider.initToolCallbacks(groupedOpenApiResources.stream()
									.map(openApiResource -> openApiResource.getOpenApiDocument(Locale.getDefault()))
									.toList());
					}
					catch (RuntimeException ex) {
						LOGGER.warn("Failed to build the OpenAPI specification. No MCP tools will be registered.", ex);
						return;
					}
				}
				else {
					io.swagger.v3.oas.models.OpenAPI openAPI = waitForOpenApi(openAPIService, aiProperties);
					if (openAPI == null) {
						LOGGER.warn("Timed out waiting for OpenAPI specification after {} seconds. "
								+ "No MCP tools will be registered.", aiProperties.getInitTimeoutSeconds());
						return;
					}
					tools = toolCallbackProvider.initToolCallbacks(openAPI);
				}
				if (tools.length == 0) {
					return;
				}
				io.modelcontextprotocol.server.McpSyncServer mcpServer = applicationContext
					.getBeanProvider(io.modelcontextprotocol.server.McpSyncServer.class).getIfAvailable();
				if (mcpServer != null) {
					for (ToolCallback tool : tools) {
						mcpServer.addTool(toSyncToolSpecification(tool));
					}
					mcpServer.notifyToolsListChanged();
					LOGGER.info("Registered {} MCP tools with the MCP server", tools.length);
					return;
				}
				// spring.ai.mcp.server.protocol=STATELESS: no session, so no tools list change to notify
				io.modelcontextprotocol.server.McpStatelessSyncServer statelessMcpServer = applicationContext
					.getBeanProvider(io.modelcontextprotocol.server.McpStatelessSyncServer.class).getIfAvailable();
				if (statelessMcpServer != null) {
					for (ToolCallback tool : tools) {
						statelessMcpServer.addTool(toStatelessSyncToolSpecification(tool));
					}
					LOGGER.info("Registered {} MCP tools with the stateless MCP server", tools.length);
					return;
				}
				LOGGER.debug("No MCP server bean found. Tools available via ToolCallbackProvider.");
			};
		}

		/**
		 * Converts a {@link ToolCallback} into a stateful MCP
		 * {@link io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification},
		 * preserving any {@link io.modelcontextprotocol.spec.McpSchema.ToolAnnotations}
		 * configured on an {@link OpenApiToolCallback}.
		 * @param tool the tool callback
		 * @return the sync tool specification
		 */
		static io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification toSyncToolSpecification(
				ToolCallback tool) {
			io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification spec = org.springframework.ai.mcp.McpToolUtils
				.toSyncToolSpecification(tool);
			io.modelcontextprotocol.spec.McpSchema.Tool enriched = withToolAnnotations(spec.tool(), tool);
			if (enriched == spec.tool()) {
				return spec;
			}
			return new io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification(enriched,
					spec.callHandler());
		}

		/**
		 * Converts a {@link ToolCallback} into a stateless MCP
		 * {@link io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification},
		 * preserving any {@link io.modelcontextprotocol.spec.McpSchema.ToolAnnotations}
		 * configured on an {@link OpenApiToolCallback}.
		 * @param tool the tool callback
		 * @return the stateless sync tool specification
		 */
		static io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification toStatelessSyncToolSpecification(
				ToolCallback tool) {
			io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification spec = org.springframework.ai.mcp.McpToolUtils
				.toStatelessSyncToolSpecification(tool, null);
			io.modelcontextprotocol.spec.McpSchema.Tool enriched = withToolAnnotations(spec.tool(), tool);
			if (enriched == spec.tool()) {
				return spec;
			}
			return io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification.builder()
				.tool(enriched)
				.callHandler(spec.callHandler())
				.build();
		}

		/**
		 * Attaches {@link io.modelcontextprotocol.spec.McpSchema.ToolAnnotations} from an
		 * {@link OpenApiToolCallback} onto the MCP {@link io.modelcontextprotocol.spec.McpSchema.Tool},
		 * returning the original tool unchanged when no annotations are configured.
		 * @param mcpTool the MCP tool built by {@code McpToolUtils}
		 * @param callback the source tool callback
		 * @return the enriched MCP tool, or {@code mcpTool} if no annotations are set
		 */
		private static io.modelcontextprotocol.spec.McpSchema.Tool withToolAnnotations(
				io.modelcontextprotocol.spec.McpSchema.Tool mcpTool, ToolCallback callback) {
			if (!(callback instanceof OpenApiToolCallback openApiTool) || openApiTool.getToolAnnotations() == null) {
				return mcpTool;
			}
			io.modelcontextprotocol.spec.McpSchema.ToolAnnotations annotations = openApiTool.getToolAnnotations();
			String title = mcpTool.title();
			if ((title == null || title.isEmpty()) && annotations.title() != null && !annotations.title().isEmpty()) {
				title = annotations.title();
			}
			return io.modelcontextprotocol.spec.McpSchema.Tool.builder()
				.name(mcpTool.name())
				.title(title)
				.description(mcpTool.description())
				.inputSchema(mcpTool.inputSchema())
				.outputSchema(mcpTool.outputSchema())
				.annotations(annotations)
				.meta(mcpTool.meta())
				.icons(mcpTool.icons())
				.build();
		}

		/**
		 * Polls the OpenAPI cache until the specification is available or the timeout
		 * expires.
		 * @param openAPIService the OpenAPI service
		 * @param aiProperties the AI properties
		 * @return the OpenAPI spec, or null if not available within the timeout
		 */
		private io.swagger.v3.oas.models.OpenAPI waitForOpenApi(OpenAPIService openAPIService,
				SpringDocAiProperties aiProperties) {
			int timeoutSeconds = aiProperties.getInitTimeoutSeconds();
			long deadline = System.currentTimeMillis() + (timeoutSeconds * 1000L);
			while (System.currentTimeMillis() < deadline) {
				io.swagger.v3.oas.models.OpenAPI openAPI = openAPIService
					.getCachedOpenAPI(Locale.getDefault());
				if (openAPI != null) {
					return openAPI;
				}
				try {
					Thread.sleep(POLL_INTERVAL_MS);
				}
				catch (InterruptedException ex) {
					Thread.currentThread().interrupt();
					return null;
				}
			}
			return null;
		}

	}

}
