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

package org.springdoc.ai.mcp;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link OpenApiToolCallback}.
 *
 * @author bnasslahsen
 */
class OpenApiToolCallbackTest {

	/**
	 * The object mapper.
	 */
	private final ObjectMapper objectMapper = new ObjectMapper();

	/**
	 * Generated tool names must be stable across JVM locales.
	 */
	@Test
	@ResourceLock(Resources.LOCALE)
	void testToolNameWithTurkishDefaultLocale() {
		Locale previous = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("tr-TR"));
			Operation operation = new Operation().operationId("getInvoiceById");
			OpenApiToolCallback callback = new OpenApiToolCallback("/invoices/{id}", HttpMethod.GET, operation, null,
					"http://localhost:8080");
			assertThat(callback.getToolDefinition().name()).isEqualTo("get_invoice_by_id");
		}
		finally {
			Locale.setDefault(previous);
		}
	}

	/**
	 * Builds a callback for {@code GET /users/{id}} with a declared path parameter.
	 * @return the callback
	 */
	private OpenApiToolCallback declaredPathParamCallback() {
		Operation operation = new Operation();
		operation.setOperationId("getUser");
		operation.setParameters(List.of(new Parameter().name("id").in("path").schema(new StringSchema())));
		return new OpenApiToolCallback("/users/{id}", HttpMethod.GET, operation, null, "http://localhost:8080");
	}

	/**
	 * Builds a callback for {@code GET /users/{id}} with no declared parameters, so the
	 * template variable is resolved by the regex fallback.
	 * @return the callback
	 */
	private OpenApiToolCallback undeclaredPathParamCallback() {
		Operation operation = new Operation();
		operation.setOperationId("getUser");
		return new OpenApiToolCallback("/users/{id}", HttpMethod.GET, operation, null, "http://localhost:8080");
	}

	/**
	 * Invokes the private {@code resolvePath} method.
	 * @param callback the callback under test
	 * @param inputJson the tool input JSON
	 * @return the resolved path
	 * @throws Exception if JSON parsing fails
	 */
	private String resolvePath(OpenApiToolCallback callback, String inputJson) throws Exception {
		JsonNode input = objectMapper.readTree(inputJson);
		return ReflectionTestUtils.invokeMethod(callback, "resolvePath", input);
	}

	/**
	 * A declared path parameter containing traversal characters must not escape its path
	 * segment.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testDeclaredPathParameterIsEncoded() throws Exception {
		String resolved = resolvePath(declaredPathParamCallback(), "{\"id\":\"1/../../actuator/env\"}");
		assertThat(resolved).isEqualTo("/users/1%2F%2E%2E%2F%2E%2E%2Factuator%2Fenv");
		assertThat(resolved.substring("/users/".length())).doesNotContain("/", "..");
	}

	/**
	 * A declared path parameter must not be able to append a query string or a fragment.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testDeclaredPathParameterCannotInjectQueryOrFragment() throws Exception {
		String resolved = resolvePath(declaredPathParamCallback(), "{\"id\":\"1?x=y#frag\"}");
		assertThat(resolved).doesNotContain("?", "#");
		assertThat(resolved).isEqualTo("/users/1%3Fx%3Dy%23frag");
	}

	/**
	 * The regex fallback branch must encode undeclared template variables too.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testUndeclaredPathVariableIsEncoded() throws Exception {
		String resolved = resolvePath(undeclaredPathParamCallback(), "{\"id\":\"a b/c\"}");
		assertThat(resolved).isEqualTo("/users/a%20b%2Fc");
	}

	/**
	 * A plain value must be left readable, with no unexpected escaping.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testPlainPathParameterIsUnchanged() throws Exception {
		assertThat(resolvePath(declaredPathParamCallback(), "{\"id\":\"42\"}")).isEqualTo("/users/42");
	}

	/**
	 * A missing path variable resolves to an empty segment.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testMissingPathVariableResolvesToEmpty() throws Exception {
		assertThat(resolvePath(undeclaredPathParamCallback(), "{}")).isEqualTo("/users/");
	}

	/**
	 * Builds a callback for {@code GET /items} with the given parameters.
	 * @param parameters the declared parameters
	 * @return the callback
	 */
	private OpenApiToolCallback itemsCallback(Parameter... parameters) {
		Operation operation = new Operation();
		operation.setOperationId("listItems");
		operation.setParameters(List.of(parameters));
		return new OpenApiToolCallback("/items", HttpMethod.GET, operation, null, "http://localhost:8080");
	}

	/**
	 * Invokes the private {@code buildQueryString} method.
	 * @param callback the callback under test
	 * @param inputJson the tool input JSON
	 * @return the query string
	 * @throws Exception if JSON parsing fails
	 */
	private String buildQueryString(OpenApiToolCallback callback, String inputJson) throws Exception {
		JsonNode input = objectMapper.readTree(inputJson);
		return ReflectionTestUtils.invokeMethod(callback, "buildQueryString", input);
	}

	/**
	 * An array query parameter is sent as one pair per element.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testArrayQueryParameterIsExploded() throws Exception {
		OpenApiToolCallback callback = itemsCallback(new Parameter().name("tag").in("query"),
				new Parameter().name("limit").in("query"));
		assertThat(buildQueryString(callback, "{\"tag\":[\"a b\",\"c&d\",null,3],\"limit\":10}"))
			.isEqualTo("tag=a+b&tag=c%26d&tag=3&limit=10");
	}

	/**
	 * An array query parameter declared with {@code explode=false} is sent as a single
	 * comma-separated pair.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testArrayQueryParameterWithoutExplodeIsCommaSeparated() throws Exception {
		OpenApiToolCallback callback = itemsCallback(new Parameter().name("tag").in("query").explode(false));
		assertThat(buildQueryString(callback, "{\"tag\":[\"a\",\"b,c\"]}")).isEqualTo("tag=a,b%2Cc");
	}

	/**
	 * A query parameter set to {@code null} is left out, like an absent one.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testNullQueryParameterIsOmitted() throws Exception {
		OpenApiToolCallback callback = itemsCallback(new Parameter().name("tag").in("query"),
				new Parameter().name("limit").in("query"));
		assertThat(buildQueryString(callback, "{\"tag\":null,\"limit\":null}")).isEmpty();
		assertThat(buildQueryString(callback, "{\"tag\":null,\"limit\":10}")).isEqualTo("limit=10");
	}

	/**
	 * An empty array query parameter is left out, whatever its {@code explode} setting.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testEmptyArrayQueryParameterIsOmitted() throws Exception {
		assertThat(buildQueryString(itemsCallback(new Parameter().name("tag").in("query")), "{\"tag\":[]}")).isEmpty();
		assertThat(buildQueryString(itemsCallback(new Parameter().name("tag").in("query").explode(false)),
				"{\"tag\":[]}"))
			.isEmpty();
	}

	/**
	 * A tool call with an array query parameter and a {@code null} one reaches the server
	 * with one pair per element and without the {@code null} parameter.
	 * @throws Exception if the server cannot be started
	 */
	@Test
	void testCallSendsArrayQueryParameterToTheServer() throws Exception {
		AtomicReference<String> receivedQuery = new AtomicReference<>();
		HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/items", exchange -> {
			receivedQuery.set(exchange.getRequestURI().getRawQuery());
			exchange.sendResponseHeaders(200, -1);
			exchange.close();
		});
		server.start();
		try {
			Operation operation = new Operation();
			operation.setOperationId("listItems");
			operation.setParameters(List.of(new Parameter().name("tag").in("query"),
					new Parameter().name("limit").in("query")));
			OpenApiToolCallback callback = new OpenApiToolCallback("/items", HttpMethod.GET, operation, null,
					"http://localhost:" + server.getAddress().getPort());
			HttpResponse<String> response = callback.callWithStatusCode("{\"tag\":[\"a\",\"b\"],\"limit\":null}");
			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(receivedQuery.get()).isEqualTo("tag=a&tag=b");
		}
		finally {
			server.stop(0);
		}
	}

	/**
	 * An array header parameter is sent comma-separated, and a {@code null} one is left
	 * out.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testArrayAndNullHeaderParameters() throws Exception {
		OpenApiToolCallback callback = itemsCallback(new Parameter().name("X-Tag").in("header"),
				new Parameter().name("X-Trace").in("header"));
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:8080/items"));
		ReflectionTestUtils.invokeMethod(callback, "addHeaders", builder,
				objectMapper.readTree("{\"X-Tag\":[\"a\",\"b\"],\"X-Trace\":null}"));
		assertThat(builder.build().headers().map()).containsOnly(Map.entry("X-Tag", List.of("a,b")));
	}

	/**
	 * An array path parameter is sent comma-separated with each element encoded, and a
	 * {@code null} one resolves to an empty segment.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testArrayAndNullPathParameters() throws Exception {
		assertThat(resolvePath(declaredPathParamCallback(), "{\"id\":[\"1\",\"a/b\"]}")).isEqualTo("/users/1,a%2Fb");
		assertThat(resolvePath(undeclaredPathParamCallback(), "{\"id\":[\"1\",\"2\"]}")).isEqualTo("/users/1,2");
		assertThat(resolvePath(declaredPathParamCallback(), "{\"id\":null}")).isEqualTo("/users/");
	}

	/**
	 * A flood of distinct unapproved mutating calls must not grow the pending-approval
	 * store without bound.
	 */
	@Test
	void testPendingApprovalsAreBounded() {
		Operation operation = new Operation();
		operation.setOperationId("createUser");
		OpenApiToolCallback callback = new OpenApiToolCallback("/users", HttpMethod.POST, operation, null,
				"http://localhost:8080");
		assertThat(callback.isRequiresApproval()).isTrue();

		Map<?, ?> pendingApprovals = (Map<?, ?>) ReflectionTestUtils.getField(OpenApiToolCallback.class,
				"PENDING_APPROVALS");
		int max = (int) ReflectionTestUtils.getField(OpenApiToolCallback.class, "MAX_PENDING_APPROVALS");
		pendingApprovals.clear();

		for (int i = 0; i < max * 3; i++) {
			assertThat(callback.call("{\"name\":\"user-" + i + "\"}")).contains("requires_human_approval");
		}
		assertThat(pendingApprovals).hasSizeLessThanOrEqualTo(max);
	}

	/**
	 * The pending-approval key must be a fixed-size digest, so a large argument payload
	 * does not translate into a large retained entry.
	 */
	@Test
	void testPendingApprovalKeyIsAFixedSizeDigest() {
		Operation operation = new Operation();
		operation.setOperationId("createUser");
		OpenApiToolCallback callback = new OpenApiToolCallback("/users", HttpMethod.POST, operation, null,
				"http://localhost:8080");

		Map<?, ?> pendingApprovals = (Map<?, ?>) ReflectionTestUtils.getField(OpenApiToolCallback.class,
				"PENDING_APPROVALS");
		pendingApprovals.clear();
		callback.call("{\"name\":\"" + "x".repeat(100_000) + "\"}");

		assertThat(pendingApprovals).hasSize(1);
		assertThat((String) pendingApprovals.keySet().iterator().next()).hasSize(64);
	}

}
