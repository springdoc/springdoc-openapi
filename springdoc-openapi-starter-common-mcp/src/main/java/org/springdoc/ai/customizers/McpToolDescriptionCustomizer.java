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

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.modelcontextprotocol.spec.McpSchema;
import io.swagger.v3.core.util.PathUtils;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import org.springdoc.ai.annotations.McpIgnore;
import org.springdoc.ai.annotations.McpToolAnnotations;
import org.springdoc.ai.annotations.McpToolDescription;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;

/**
 * A built-in {@link McpToolCustomizer} that reads {@link McpToolDescription},
 * {@link McpToolAnnotations}, and {@link McpIgnore} annotations from controller handler
 * methods and applies them to the tool definition. This customizer runs at
 * {@link Ordered#HIGHEST_PRECEDENCE} so that user-registered customizers can further
 * modify the annotation-provided values.
 *
 * <p>
 * The annotations of a handler method are matched to the operations of the OpenAPI
 * specification by HTTP method and path, so that they apply to the operations of that
 * handler method only, even when springdoc makes the operationIds of several controllers
 * unique with a suffix.
 *
 * @author bnasslahsen
 */
public class McpToolDescriptionCustomizer implements McpToolCustomizer, Ordered {

	/**
	 * The key of the endpoints mapped to every HTTP method.
	 */
	private static final String ANY_METHOD = "*";

	/**
	 * Matches a path variable, with or without a regular expression.
	 */
	private static final Pattern PATH_VARIABLE = Pattern.compile("\\{[^/]*?}");

	/**
	 * Map of endpoint key to {@link McpToolDescription} annotation.
	 */
	private final Map<String, McpToolDescription> descriptionsByEndpoint = new HashMap<>();

	/**
	 * Set of endpoint keys to exclude from MCP tool exposure.
	 */
	private final Set<String> excludedEndpoints = new HashSet<>();

	/**
	 * Map of endpoint key to {@link McpToolAnnotations} annotation.
	 */
	private final Map<String, McpToolAnnotations> toolAnnotationsByEndpoint = new HashMap<>();

	/**
	 * Map of operationId to {@link McpToolDescription} annotation, for the deprecated
	 * constructor.
	 */
	private final Map<String, McpToolDescription> annotationsByOperationId;

	/**
	 * Set of operationIds to exclude from MCP tool exposure, for the deprecated
	 * constructor.
	 */
	private final Set<String> excludedOperationIds;

	/**
	 * Constructs a new McpToolDescriptionCustomizer from the handler methods and the
	 * endpoints they are mapped to.
	 * @param endpoints the endpoints of the handler methods
	 */
	public McpToolDescriptionCustomizer(Collection<HandlerEndpoint> endpoints) {
		this.annotationsByOperationId = Collections.emptyMap();
		this.excludedOperationIds = Collections.emptySet();
		for (HandlerEndpoint endpoint : endpoints) {
			HandlerMethod hm = endpoint.handlerMethod();
			boolean ignored = isIgnored(hm);
			McpToolDescription description = hm.getMethodAnnotation(McpToolDescription.class);
			McpToolAnnotations toolAnnotations = hm.getMethodAnnotation(McpToolAnnotations.class);
			if (!ignored && description == null && toolAnnotations == null) {
				continue;
			}
			for (String key : endpointKeys(endpoint)) {
				if (ignored) {
					excludedEndpoints.add(key);
				}
				if (description != null) {
					descriptionsByEndpoint.putIfAbsent(key, description);
				}
				if (toolAnnotations != null) {
					toolAnnotationsByEndpoint.putIfAbsent(key, toolAnnotations);
				}
			}
		}
	}

	/**
	 * Constructs a new McpToolDescriptionCustomizer from pre-built annotation data.
	 * @param annotationsByOperationId map of operationId to description annotation
	 * @param excludedOperationIds set of operationIds to exclude
	 * @deprecated since 3.3.1, use {@link #McpToolDescriptionCustomizer(Collection)}: an
	 * operationId resolved from a method name may be given to another operation
	 */
	@Deprecated(since = "3.3.1", forRemoval = true)
	public McpToolDescriptionCustomizer(Map<String, McpToolDescription> annotationsByOperationId,
			Set<String> excludedOperationIds) {
		this.annotationsByOperationId = annotationsByOperationId;
		this.excludedOperationIds = excludedOperationIds;
	}

	/**
	 * Builds a map of operationId to {@link McpToolDescription} from a collection of
	 * handler methods. The operationId is resolved from the
	 * {@link io.swagger.v3.oas.annotations.Operation} annotation if present, otherwise
	 * from the method name.
	 * @param handlerMethods the handler methods to scan
	 * @return the annotation map keyed by operationId
	 * @deprecated since 3.3.1, use {@link #McpToolDescriptionCustomizer(Collection)}
	 */
	@Deprecated(since = "3.3.1", forRemoval = true)
	public static Map<String, McpToolDescription> buildAnnotationMap(Collection<HandlerMethod> handlerMethods) {
		Map<String, McpToolDescription> map = new HashMap<>();
		for (HandlerMethod hm : handlerMethods) {
			McpToolDescription desc = hm.getMethodAnnotation(McpToolDescription.class);
			if (desc != null) {
				map.put(resolveOperationId(hm), desc);
			}
		}
		return map;
	}

	/**
	 * Builds a set of operationIds that should be excluded from MCP tool exposure based
	 * on the presence of {@link McpIgnore} on the handler method or its declaring class.
	 * @param handlerMethods the handler methods to scan
	 * @return the set of excluded operationIds
	 * @deprecated since 3.3.1, use {@link #McpToolDescriptionCustomizer(Collection)}
	 */
	@Deprecated(since = "3.3.1", forRemoval = true)
	public static Set<String> buildExcludedOperationIds(Collection<HandlerMethod> handlerMethods) {
		Set<String> excluded = new HashSet<>();
		for (HandlerMethod hm : handlerMethods) {
			if (isIgnored(hm)) {
				excluded.add(resolveOperationId(hm));
			}
		}
		return excluded;
	}

	/**
	 * Whether the handler method or its controller is annotated with {@link McpIgnore}.
	 * @param hm the handler method
	 * @return whether the handler method is excluded from MCP tool exposure
	 */
	private static boolean isIgnored(HandlerMethod hm) {
		return hm.getMethodAnnotation(McpIgnore.class) != null
				|| AnnotatedElementUtils.hasAnnotation(hm.getBeanType(), McpIgnore.class);
	}

	/**
	 * Returns the keys of an endpoint: one for each path pattern and HTTP method, or
	 * for each path pattern with {@link #ANY_METHOD} when the mapping restricts no
	 * method.
	 * @param endpoint the endpoint
	 * @return the endpoint keys
	 */
	private static Set<String> endpointKeys(HandlerEndpoint endpoint) {
		Set<String> keys = new HashSet<>();
		for (String pattern : endpoint.patterns()) {
			String path = normalizePath(PathUtils.parsePath(pattern, new HashMap<>()));
			if (endpoint.methods().isEmpty()) {
				keys.add(endpointKey(ANY_METHOD, path));
			}
			else {
				for (String method : endpoint.methods()) {
					keys.add(endpointKey(method, path));
				}
			}
		}
		return keys;
	}

	/**
	 * Returns the key of an HTTP method and a path.
	 * @param method the HTTP method
	 * @param path the normalized path
	 * @return the endpoint key
	 */
	private static String endpointKey(String method, String path) {
		return method + " " + path;
	}

	/**
	 * Normalizes a path so that a mapping pattern and the path springdoc documents for it
	 * are equal: the path variables lose their name and regular expression, and the
	 * wildcards are removed.
	 * @param path the path
	 * @return the normalized path
	 */
	private static String normalizePath(String path) {
		return PATH_VARIABLE.matcher(path).replaceAll("{}").replace("*", "");
	}

	/**
	 * Finds the annotation registered for an operation, by HTTP method and path.
	 * @param annotations the annotations by endpoint key
	 * @param method the HTTP method
	 * @param path the normalized path
	 * @param <T> the annotation type
	 * @return the annotation, or {@code null}
	 */
	private static <T> T findByEndpoint(Map<String, T> annotations, String method, String path) {
		T annotation = annotations.get(endpointKey(method, path));
		return (annotation != null) ? annotation : annotations.get(endpointKey(ANY_METHOD, path));
	}

	private static String resolveOperationId(HandlerMethod hm) {
		io.swagger.v3.oas.annotations.Operation op = hm
			.getMethodAnnotation(io.swagger.v3.oas.annotations.Operation.class);
		if (op != null && !op.operationId().isEmpty()) {
			return op.operationId();
		}
		return hm.getMethod().getName();
	}

	@Override
	public McpToolDefinitionContext customize(McpToolDefinitionContext context, String path,
			PathItem.HttpMethod method, Operation operation) {
		String httpMethod = method.name();
		String normalizedPath = normalizePath(path);
		if (excludedEndpoints.contains(endpointKey(httpMethod, normalizedPath))
				|| excludedEndpoints.contains(endpointKey(ANY_METHOD, normalizedPath))
				|| excludedOperationIds.contains(operation.getOperationId())) {
			context.setExclude(true);
			return context;
		}
		McpToolDescription ann = findByEndpoint(descriptionsByEndpoint, httpMethod, normalizedPath);
		if (ann == null) {
			ann = annotationsByOperationId.get(operation.getOperationId());
		}
		if (ann != null) {
			context.setDescription(ann.value());
			if (!ann.name().isEmpty()) {
				context.setName(ann.name());
			}
		}
		McpToolAnnotations toolAnnotations = findByEndpoint(toolAnnotationsByEndpoint, httpMethod, normalizedPath);
		if (toolAnnotations != null) {
			McpSchema.ToolAnnotations.Builder builder = McpSchema.ToolAnnotations.builder()
				.readOnlyHint(toolAnnotations.readOnlyHint())
				.destructiveHint(toolAnnotations.destructiveHint())
				.idempotentHint(toolAnnotations.idempotentHint())
				.openWorldHint(toolAnnotations.openWorldHint());
			if (!toolAnnotations.title().isEmpty()) {
				builder.title(toolAnnotations.title());
			}
			context.setAnnotations(builder.build());
		}
		return context;
	}

	@Override
	public int getOrder() {
		return Ordered.HIGHEST_PRECEDENCE;
	}

	/**
	 * A handler method and the endpoints it is mapped to.
	 *
	 * @param patterns the path patterns of the mapping
	 * @param methods the HTTP methods of the mapping, empty when it restricts no method
	 * @param handlerMethod the handler method
	 */
	public record HandlerEndpoint(Set<String> patterns, Set<String> methods, HandlerMethod handlerMethod) {
	}

}
