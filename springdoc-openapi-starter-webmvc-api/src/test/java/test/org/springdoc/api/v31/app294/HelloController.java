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

package test.org.springdoc.api.v31.app294;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The type Hello controller.
 *
 * @author emreekiziltoprak
 */
@RestController
public class HelloController {

	@GetMapping("/books/{id}")
	public String book(@PathVariable Long id) throws BookNotFoundException {
		return null;
	}

	@GetMapping("/authors")
	public String authors() {
		return null;
	}

	/**
	 * A checked exception, documented only on the operations that declare it.
	 */
	public static class BookNotFoundException extends Exception {

	}

}
