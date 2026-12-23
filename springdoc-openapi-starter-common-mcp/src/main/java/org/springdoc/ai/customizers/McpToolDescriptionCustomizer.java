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

package org.springdoc.ai.customizers;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import org.springdoc.ai.annotations.McpIgnore;
import org.springdoc.ai.annotations.McpToolDescription;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

/**
 * A built-in {@link McpToolCustomizer} that reads {@link McpToolDescription} annotations
 * from controller handler methods and applies the annotation values to the tool
 * definition. This customizer runs at {@link Ordered#HIGHEST_PRECEDENCE} so that
 * user-registered customizers can further modify the annotation-provided values.
 *
 * @author bnasslahsen
 * @author Vansham Aggarwal
 */
public class McpToolDescriptionCustomizer implements McpToolCustomizer, Ordered {

	/**
	 * Pattern matching a path variable with a regular expression constraint, for
	 * example {@code {id:\d+}}.
	 */
	private static final Pattern PATH_VARIABLE_PATTERN = Pattern.compile("\\{([^}:]+):[^}]+}");

	/**
	 * Map of endpoint to {@link McpToolDescription} annotation. An endpoint key is
	 * composed of the HTTP method and the path, for example {@code GET /orders/{id}}.
	 * The HTTP method is {@code *} when the handler mapping does not restrict the
	 * methods it matches.
	 */
	private final Map<String, McpToolDescription> annotationsByEndpoint;

	/**
	 * Set of endpoints to exclude from MCP tool exposure, using the same key format
	 * as {@link #annotationsByEndpoint}.
	 */
	private final Set<String> excludedEndpoints;

	/**
	 * Constructs a new McpToolDescriptionCustomizer from pre-built annotation data.
	 * @param annotationsByEndpoint map of endpoint to annotation
	 * @param excludedEndpoints set of endpoints to exclude
	 */
	public McpToolDescriptionCustomizer(Map<String, McpToolDescription> annotationsByEndpoint,
			Set<String> excludedEndpoints) {
		this.annotationsByEndpoint = annotationsByEndpoint;
		this.excludedEndpoints = excludedEndpoints;
	}

	/**
	 * Builds the endpoint key for the given HTTP method and path. Path variable
	 * regular expression constraints are removed so that the key matches the path
	 * as it appears in the OpenAPI document, for example {@code /orders/{id}} for a
	 * handler mapped to {@code /orders/{id:\d+}}.
	 * @param httpMethod the HTTP method name, or {@code *} to match every method
	 * @param path the path pattern
	 * @return the endpoint key
	 */
	public static String endpointKey(String httpMethod, String path) {
		return httpMethod + " " + PATH_VARIABLE_PATTERN.matcher(path).replaceAll("{$1}");
	}

	/**
	 * Builds a map of endpoint to {@link McpToolDescription} from handler methods
	 * keyed by endpoint. Keying by endpoint rather than operationId keeps the
	 * annotation attached to its own operation when operationIds are disambiguated
	 * for duplicate method names.
	 * @param handlerMethodsByEndpoint the handler methods to scan, keyed by endpoint
	 * @return the annotation map keyed by endpoint
	 */
	public static Map<String, McpToolDescription> buildAnnotationMap(
			Map<String, HandlerMethod> handlerMethodsByEndpoint) {
		Map<String, McpToolDescription> map = new HashMap<>();
		handlerMethodsByEndpoint.forEach((endpoint, hm) -> {
			McpToolDescription desc = hm.getMethodAnnotation(McpToolDescription.class);
			if (desc != null) {
				map.put(endpoint, desc);
			}
		});
		return map;
	}

	/**
	 * Builds a set of endpoints that should be excluded from MCP tool exposure based
	 * on the presence of {@link McpIgnore} on the handler method or its declaring
	 * class. Keying by endpoint rather than operationId ensures that an ignored
	 * operation stays excluded when its operationId is disambiguated, and that
	 * same-named operations in other controllers are not excluded by mistake.
	 * @param handlerMethodsByEndpoint the handler methods to scan, keyed by endpoint
	 * @return the set of excluded endpoints
	 */
	public static Set<String> buildExcludedEndpoints(Map<String, HandlerMethod> handlerMethodsByEndpoint) {
		Set<String> excluded = new HashSet<>();
		handlerMethodsByEndpoint.forEach((endpoint, hm) -> {
			boolean ignored = hm.getMethodAnnotation(McpIgnore.class) != null
					|| AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), McpIgnore.class);
			if (ignored) {
				excluded.add(endpoint);
			}
		});
		return excluded;
	}

	@Override
	public McpToolDefinitionContext customize(McpToolDefinitionContext context, String path,
			PathItem.HttpMethod method, Operation operation) {
		String endpoint = endpointKey(method.name(), path);
		if (excludedEndpoints.contains(endpoint) || excludedEndpoints.contains(endpointKey("*", path))) {
			context.setExclude(true);
			return context;
		}
		McpToolDescription ann = annotationsByEndpoint.get(endpoint);
		if (ann == null) {
			ann = annotationsByEndpoint.get(endpointKey("*", path));
		}
		if (ann != null) {
			context.setDescription(ann.value());
			if (!ann.name().isEmpty()) {
				context.setName(ann.name());
			}
		}
		return context;
	}

	@Override
	public int getOrder() {
		return Ordered.HIGHEST_PRECEDENCE;
	}

}
