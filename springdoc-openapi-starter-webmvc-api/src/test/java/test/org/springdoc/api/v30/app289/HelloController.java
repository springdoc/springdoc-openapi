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

package test.org.springdoc.api.v30.app289;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The type Hello controller.
 *
 * @author Vadim Lazuk
 */
@RestController
public class HelloController {

	@GetMapping("/stats")
	public Stats stats() {
		return null;
	}

	/**
	 * A query parameter declared with one of the primitive optional types.
	 * @param page the page number, if any
	 * @return the page number
	 */
	@GetMapping("/page")
	public OptionalLong page(@RequestParam(required = false) OptionalInt page) {
		return null;
	}

	/**
	 * A response with a property declared with each of the primitive optional types, and with
	 * {@code Optional} for comparison.
	 *
	 * @param count the count
	 * @param total the total
	 * @param average the average
	 * @param label the label
	 */
	public record Stats(OptionalInt count, OptionalLong total, OptionalDouble average, Optional<String> label) {

	}

}
