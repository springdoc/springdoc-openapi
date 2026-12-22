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

package test.org.springdoc.api.v30.app290;

import java.time.LocalDate;

import org.springdoc.core.annotations.ParameterObject;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The type Hello controller.
 *
 * @author Vadim Lazuk
 */
@RestController
public class HelloController {

	/**
	 * The type Range.
	 *
	 * @param <T> the type of the bounds
	 */
	public record Range<T>(T from, T to) {

	}

	/**
	 * The type Pair.
	 *
	 * @param <A> the type of the first value
	 * @param <B> the type of the second value
	 */
	public record Pair<A, B>(A first, B second) {

	}

	/**
	 * The type Foo.
	 *
	 * @param id the id
	 * @param name the name
	 */
	public record Foo(Long id, String name) {

	}

	/**
	 * The type Query.
	 *
	 * @param <T> the type of the cursor
	 */
	public record Query<T>(T after, Integer limit) {

	}

	/**
	 * A parameter object whose type variable is bound to a simple type.
	 * @param range the range
	 * @return nothing
	 */
	@GetMapping("/range")
	public String range(@ParameterObject Range<LocalDate> range) {
		return null;
	}

	@GetMapping("/pair")
	public String pair(@ParameterObject Pair<String, Integer> pair) {
		return null;
	}

	@GetMapping("/query")
	public String query(@ParameterObject Query<Foo> query) {
		return null;
	}

}
