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
package org.springdoc.core.customizers

import io.swagger.v3.core.converter.ModelConverters
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.Operation
import io.swagger.v3.oas.models.PathItem
import io.swagger.v3.oas.models.Paths
import io.swagger.v3.oas.models.callbacks.Callback
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.Discriminator
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.parameters.RequestBody
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.responses.ApiResponses
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springdoc.core.properties.SpringDocConfigProperties
import org.springdoc.core.providers.ObjectMapperProvider

/**
 * Tests the [KotlinRequestSchemaCustomizer] on documents built by hand, with the `required`
 * lists jackson-module-kotlin gives: every non-null property, including the ones with a
 * default value.
 *
 * @author bnasslahsen
 */
class KotlinRequestSchemaCustomizerTest {

	data class Item(val id: String, val count: Int = 1)

	data class Event(val type: String, val retries: Int = 0)

	data class EventAck(val received: Boolean, val note: String = "ok")

	data class Circle(val radius: Double = 1.0)

	data class Square(val side: Double)

	private val customizer = KotlinRequestSchemaCustomizer(ObjectMapperProvider(SpringDocConfigProperties()))

	private lateinit var schemas: MutableMap<String, Schema<*>>

	@BeforeEach
	fun resolveModels() {
		val modelConverters = ModelConverters(true)
		modelConverters.addConverter(customizer)
		schemas = LinkedHashMap()
		for (type in listOf(Item::class.java, Event::class.java, EventAck::class.java, Circle::class.java, Square::class.java)) {
			@Suppress("UNCHECKED_CAST")
			schemas.putAll(modelConverters.readAll(type) as Map<String, Schema<*>>)
		}
		schemas.values.forEach { it.required = it.properties.keys.toList() }
	}

	/**
	 * With several Spring contexts in one JVM, the converter registered by the context started
	 * last resolves the schemas of every context, while each context customizes its document
	 * with its own bean. The request side must be documented anyway.
	 *
	 * @see <a href="https://github.com/springdoc/springdoc-openapi/issues/3496">#3496</a>
	 */
	@Test
	fun requestSideIsDocumentedByAnotherInstanceThanTheResolvingOne() {
		val openApi = document(PathItem().post(Operation().requestBody(body("Item"))
			.responses(ApiResponses().addApiResponse("200", response("Item")))))

		KotlinRequestSchemaCustomizer(ObjectMapperProvider(SpringDocConfigProperties())).customise(openApi)

		assertThat(openApi.components.schemas["ItemRequest"]!!.required).containsExactly("id")
		assertThat(openApi.components.schemas["Item"]!!.required).containsExactlyInAnyOrder("id", "count")
	}

	@Test
	fun callbackRequestIsWrittenAndCallbackResponseIsRead() {
		val callback = Callback().addPathItem("{\$request.body#/url}", PathItem().post(Operation()
			.requestBody(body("Event"))
			.responses(ApiResponses().addApiResponse("200", response("EventAck")))))
		val openApi = document(PathItem().post(Operation().responses(ApiResponses().addApiResponse("200", response("Item")))
			.callbacks(mapOf("onEvent" to callback))))

		customizer.customise(openApi)

		assertThat(openApi.components.schemas).doesNotContainKeys("EventRequest", "EventAckRequest")
		assertThat(openApi.components.schemas["Event"]!!.required).containsExactlyInAnyOrder("type", "retries")
		assertThat(openApi.components.schemas["EventAck"]!!.required).containsExactly("received")
		assertThat(openApi.components.schemas["Item"]!!.required).containsExactlyInAnyOrder("id", "count")
	}

	@Test
	fun webhookRequestIsWritten() {
		val openApi = document(PathItem().post(Operation().requestBody(body("Item"))))
		openApi.addWebhooks("event", PathItem().post(Operation().requestBody(body("Event"))))

		customizer.customise(openApi)

		assertThat(openApi.components.schemas["Event"]!!.required).containsExactlyInAnyOrder("type", "retries")
		assertThat(openApi.components.schemas["Item"]!!.required).containsExactly("id")
	}

	@Test
	fun componentRequestBodyPointsToTheRequestCopy() {
		val openApi = document(PathItem().post(Operation()
			.requestBody(RequestBody().`$ref`("#/components/requestBodies/ItemBody"))
			.responses(ApiResponses().addApiResponse("200", response("Item")))))
		openApi.components.addRequestBodies("ItemBody", body("Item"))

		customizer.customise(openApi)

		assertThat(openApi.components.requestBodies["ItemBody"]!!.content["application/json"]!!.schema.`$ref`)
			.isEqualTo("#/components/schemas/ItemRequest")
		assertThat(openApi.components.schemas["ItemRequest"]!!.required).containsExactly("id")
		assertThat(openApi.components.schemas["Item"]!!.required).containsExactlyInAnyOrder("id", "count")
	}

	@Test
	fun discriminatorMappingPointsToTheRequestCopies() {
		schemas["Shape"] = Schema<Any>().oneOf(listOf(ref("Circle"), ref("Square")))
			.discriminator(Discriminator().propertyName("kind")
				.mapping("circle", "#/components/schemas/Circle").mapping("square", "#/components/schemas/Square"))
		val openApi = document(PathItem().post(Operation().requestBody(body("Shape"))
			.responses(ApiResponses().addApiResponse("200", response("Shape")))))

		customizer.customise(openApi)

		val shapeRequest = openApi.components.schemas["ShapeRequest"]!!
		assertThat(shapeRequest.discriminator.mapping).containsEntry("circle", "#/components/schemas/CircleRequest")
			.containsEntry("square", "#/components/schemas/Square")
		assertThat(shapeRequest.oneOf.map { it.`$ref` }).containsExactly("#/components/schemas/CircleRequest", "#/components/schemas/Square")
		assertThat(openApi.components.schemas["Shape"]!!.discriminator.mapping).containsEntry("circle", "#/components/schemas/Circle")
		assertThat(openApi.components.schemas["CircleRequest"]!!.required).isNull()
		assertThat(openApi.components.schemas).doesNotContainKey("SquareRequest")
	}

	@Test
	fun requestCopyNameAvoidsAnExistingSchema() {
		schemas["ItemRequest"] = Schema<Any>().type("object")
		val openApi = document(PathItem().post(Operation().requestBody(body("Item"))
			.responses(ApiResponses().addApiResponse("200", response("Item")))))

		customizer.customise(openApi)

		assertThat(openApi.components.schemas["ItemRequest"]!!.properties).isNull()
		assertThat(openApi.components.schemas["ItemRequest1"]!!.required).containsExactly("id")
		assertThat(openApi.paths["/test"]!!.post.requestBody.content["application/json"]!!.schema.`$ref`)
			.isEqualTo("#/components/schemas/ItemRequest1")
	}

	@Test
	fun sharedRootSchemaIsNotChanged() {
		val shared = ref("Item")
		val openApi = document(PathItem().post(Operation()
			.requestBody(RequestBody().content(Content().addMediaType("application/json", MediaType().schema(shared))))
			.responses(ApiResponses().addApiResponse("200", ApiResponse().content(Content().addMediaType("application/json", MediaType().schema(shared)))))))

		customizer.customise(openApi)

		assertThat(shared.`$ref`).isEqualTo("#/components/schemas/Item")
		assertThat(openApi.paths["/test"]!!.post.requestBody.content["application/json"]!!.schema.`$ref`)
			.isEqualTo("#/components/schemas/ItemRequest")
	}

	private fun document(pathItem: PathItem): OpenAPI {
		@Suppress("UNCHECKED_CAST")
		val components = Components().schemas(schemas as MutableMap<String, Schema<Any>>)
		return OpenAPI().components(components).paths(Paths().addPathItem("/test", pathItem))
	}

	private fun ref(name: String): Schema<Any> = Schema<Any>().`$ref`("#/components/schemas/$name")

	private fun body(name: String): RequestBody = RequestBody().content(Content().addMediaType("application/json", MediaType().schema(ref(name))))

	private fun response(name: String): ApiResponse = ApiResponse().content(Content().addMediaType("application/json", MediaType().schema(ref(name))))
}
