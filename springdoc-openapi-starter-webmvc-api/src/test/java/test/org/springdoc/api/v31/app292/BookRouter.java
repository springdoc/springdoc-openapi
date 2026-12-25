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

package test.org.springdoc.api.v31.app292;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import static org.springdoc.core.fn.builders.apiresponse.Builder.responseBuilder;
import static org.springdoc.webmvc.core.fn.SpringdocRouteBuilder.route;
import static org.springframework.web.servlet.function.RequestPredicates.accept;
import static org.springframework.web.servlet.function.RequestPredicates.path;
import static org.springframework.web.servlet.function.ServerResponse.ok;

/**
 * The Book router.
 *
 * @author iamurali
 */
@Configuration
class BookRouter {

	@Bean
	RouterFunction<ServerResponse> bookRoutes() {
		return route()
				.nest(accept(MediaType.APPLICATION_XML), () -> route()
						.nest(path("/xml"), () -> route()
								.GET("/books", req -> ok().build(), ops -> ops.operationId("getXmlBooks")
										.response(responseBuilder().responseCode("200").implementation(String.class)))
								.build())
						.GET("/xml/authors", req -> ok().build(), ops -> ops.operationId("getXmlAuthors")
								.response(responseBuilder().responseCode("200").implementation(String.class)))
						.build())
				.GET("/books", req -> ok().build(), ops -> ops.operationId("getBooks")
						.response(responseBuilder().responseCode("200").implementation(String.class)))
				.build();
	}
}
