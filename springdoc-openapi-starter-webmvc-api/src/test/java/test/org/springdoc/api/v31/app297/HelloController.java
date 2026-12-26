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

package test.org.springdoc.api.v31.app297;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Two overloaded operations that consume JSON and produce plain text.
 *
 * @author bnasslahsen
 */
@RestController
public class HelloController {

	@Operation(requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = "application/json", schema = @Schema(implementation = Cat.class))))
	@PostMapping(value = "/pets", consumes = "application/json", produces = "text/plain", headers = "X-Pet=cat")
	public String addCat(@RequestBody Cat cat) {
		return "cat";
	}

	@Operation(requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = "application/json", schema = @Schema(implementation = Dog.class))))
	@PostMapping(value = "/pets", consumes = "application/json", produces = "text/plain", headers = "X-Pet=dog")
	public String addDog(@RequestBody Dog dog) {
		return "dog";
	}

	public record Cat(String name, boolean indoor) {
	}

	public record Dog(String name, String breed) {
	}

}
