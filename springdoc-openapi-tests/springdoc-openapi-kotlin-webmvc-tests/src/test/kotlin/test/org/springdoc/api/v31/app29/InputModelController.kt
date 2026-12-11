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
package test.org.springdoc.api.v31.app29

import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.media.Schema
import org.springdoc.core.annotations.InputModel
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@InputModel
data class AnnotatedThing(
	val name: String,
	val tags: List<String> = emptyList(),
	val note: String? = null,
	@get:JsonProperty("renamed_default")
	val renamedDefault: String = "",
	@get:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
	val forced: String = "forced",
)

data class PlainThing(
	val name: String,
	val tags: List<String> = emptyList(),
)

data class Wrapper(
	val annotated: AnnotatedThing,
	val plain: PlainThing,
	val count: Int = 0,
	val items: List<AnnotatedThing> = emptyList(),
)

@RestController
class InputModelController {

	@PostMapping("/annotated")
	fun createAnnotated(@RequestBody thing: AnnotatedThing) = Unit

	@PostMapping("/plain")
	fun createPlain(@RequestBody thing: PlainThing) = Unit

	@org.springframework.web.bind.annotation.GetMapping("/annotated")
	fun readAnnotated(): AnnotatedThing = AnnotatedThing("n")

	@PostMapping("/wrapped")
	fun createWrapped(@RequestBody wrapper: Wrapper) = Unit
}
