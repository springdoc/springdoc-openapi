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
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

/**
 * Read only: the properties with a default value are optional.
 */
data class CreateThing(val name: String, val tags: List<String> = emptyList(), val note: String? = null)

/**
 * Read and written: a request copy makes the properties with a default value optional, except
 * the one marked as required.
 */
data class Item(
	val id: String,
	val count: Int = 1,
	@JsonProperty("display_name") val displayName: String = "item",
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) val forced: String = "forced"
)

/**
 * Read and written, without default values: a request copy references the request copy of [Item].
 */
data class Order(val reference: String, val items: List<Item>)

/**
 * Written only: the properties with a default value stay required.
 */
data class Summary(val total: Int, val label: String = "none")

/**
 * Read and written polymorphic type.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(JsonSubTypes.Type(value = Circle::class, name = "circle"), JsonSubTypes.Type(value = Square::class, name = "square"))
sealed class Shape

/**
 * A subtype with a default value.
 */
data class Circle(val radius: Double = 1.0) : Shape()

/**
 * A subtype without a default value.
 */
data class Square(val side: Double) : Shape()

/**
 * The type Request schema controller.
 *
 * @author bnasslahsen
 */
@RestController
class RequestSchemaController {

	@PostMapping("/things")
	fun createThing(@RequestBody thing: CreateThing) {
	}

	@PostMapping("/items")
	fun createItem(@RequestBody item: Item): Item = item

	@GetMapping("/items/{id}")
	fun getItem(@PathVariable id: String): Item = Item(id)

	@PostMapping("/orders")
	fun createOrder(@RequestBody order: Order): Order = order

	@GetMapping("/summary")
	fun summary(): Summary = Summary(0)

	@PostMapping("/shapes")
	fun createShape(@RequestBody shape: Shape): Shape = shape
}
