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
package test.org.springdoc.api.v31.app291;

import io.swagger.v3.oas.annotations.Operation;
import org.springdoc.core.annotations.RouterOperation;
import org.springdoc.core.annotations.RouterOperations;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springframework.web.servlet.function.RequestPredicates.POST;
import static org.springframework.web.servlet.function.RequestPredicates.PUT;
import static org.springframework.web.servlet.function.RequestPredicates.accept;
import static org.springframework.web.servlet.function.RequestPredicates.contentType;
import static org.springframework.web.servlet.function.RouterFunctions.route;
import static org.springframework.web.servlet.function.ServerResponse.ok;

/**
 * Two routes on the same path that produce the same media type and only differ by the
 * media type they consume. The router operations do not declare a method, so they have
 * to be matched on path, produces and consumes.
 *
 * @author iamurali
 */
@Configuration
class BookRouter {

	@Bean
	@RouterOperations({
			@RouterOperation(path = "/books", produces = MediaType.APPLICATION_JSON_VALUE, consumes = MediaType.APPLICATION_JSON_VALUE,
					beanClass = BookHandler.class, beanMethod = "createFromJson", operation = @Operation(operationId = "createFromJson")),
			@RouterOperation(path = "/books", produces = MediaType.APPLICATION_JSON_VALUE, consumes = MediaType.APPLICATION_XML_VALUE,
					beanClass = BookHandler.class, beanMethod = "createFromXml", operation = @Operation(operationId = "createFromXml")) })
	RouterFunction<ServerResponse> bookRoutes() {
		return route(POST("/books").and(contentType(MediaType.APPLICATION_JSON)).and(accept(MediaType.APPLICATION_JSON)), req -> ok().build())
				.andRoute(PUT("/books").and(contentType(MediaType.APPLICATION_XML)).and(accept(MediaType.APPLICATION_JSON)), req -> ok().build());
	}
}
