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

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link OpenApiSchemaConverter}.
 *
 * @author bnasslahsen
 */
class OpenApiSchemaConverterTest {

	/**
	 * The object mapper.
	 */
	private final ObjectMapper objectMapper = new ObjectMapper();

	/**
	 * Test that path and query parameters are correctly converted to JSON Schema.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testParametersConvertedToSchema() throws Exception {
		Operation operation = new Operation();
		Parameter pathParam = new Parameter().name("id").in("path").required(true).schema(new StringSchema());
		Parameter queryParam = new Parameter().name("filter")
			.in("query")
			.required(false)
			.description("Filter criteria")
			.schema(new StringSchema());
		operation.setParameters(List.of(pathParam, queryParam));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/users/{id}", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		assertThat(schema.get("type").asText()).isEqualTo("object");
		assertThat(schema.get("properties").has("id")).isTrue();
		assertThat(schema.get("properties").has("filter")).isTrue();
		assertThat(schema.get("properties").get("id").get("type").asText()).isEqualTo("string");
		assertThat(schema.get("properties").get("filter").get("description").asText()).isEqualTo("Filter criteria");

		// Check required
		boolean idRequired = false;
		for (JsonNode req : schema.get("required")) {
			if ("id".equals(req.asText())) {
				idRequired = true;
			}
		}
		assertThat(idRequired).isTrue();
	}

	/**
	 * Test that a request body is correctly added to the schema.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testRequestBodyConvertedToSchema() throws Exception {
		Operation operation = new Operation();
		Schema<Object> bodySchema = new Schema<>();
		bodySchema.setType("object");
		bodySchema.setProperties(Map.of("name", new StringSchema().description("User name"), "email",
				new StringSchema().description("User email")));
		MediaType mediaType = new MediaType().schema(bodySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		assertThat(schema.get("properties").has("body")).isTrue();
		assertThat(schema.get("properties").get("body").get("type").asText()).isEqualTo("object");
		assertThat(schema.get("properties").get("body").has("properties")).isTrue();

		// Check required contains "body"
		boolean bodyRequired = false;
		for (JsonNode req : schema.get("required")) {
			if ("body".equals(req.asText())) {
				bodyRequired = true;
			}
		}
		assertThat(bodyRequired).isTrue();
	}

	/**
	 * Test that $ref schemas are resolved against Components.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testRefSchemaResolution() throws Exception {
		Components components = new Components();
		Schema<Object> userSchema = new Schema<>();
		userSchema.setType("object");
		userSchema.setProperties(Map.of("name", new StringSchema()));
		components.addSchemas("User", userSchema);

		Schema<?> refSchema = new Schema<>();
		refSchema.set$ref("#/components/schemas/User");

		Schema<?> resolved = OpenApiSchemaConverter.resolveSchema(refSchema, components);
		assertThat(resolved.getType()).isEqualTo("object");
		assertThat(resolved.getProperties()).containsKey("name");
	}

	/**
	 * Test that an operation with no parameters produces an empty schema.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testEmptyOperationProducesEmptySchema() throws Exception {
		Operation operation = new Operation();

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		assertThat(schema.get("type").asText()).isEqualTo("object");
		assertThat(schema.get("properties").isEmpty()).isTrue();
		assertThat(schema.get("required").isEmpty()).isTrue();
	}

	/**
	 * Test that undeclared path template variables are added as required string
	 * properties.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testUndeclaredPathVariablesAddedToSchema() throws Exception {
		Operation operation = new Operation();

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/api/v{api}/users", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		assertThat(schema.get("type").asText()).isEqualTo("object");
		assertThat(schema.get("properties").has("api")).isTrue();
		assertThat(schema.get("properties").get("api").get("type").asText()).isEqualTo("string");

		boolean apiRequired = false;
		for (JsonNode req : schema.get("required")) {
			if ("api".equals(req.asText())) {
				apiRequired = true;
			}
		}
		assertThat(apiRequired).isTrue();
	}

	/**
	 * Test that enum values and default are correctly propagated to the JSON Schema.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testEnumAndDefaultConvertedToSchema() throws Exception {
		Operation operation = new Operation();
		StringSchema versionSchema = new StringSchema();
		versionSchema.setDefault("1.0");
		versionSchema.setEnum(List.of("1.0", "v2"));
		Parameter versionParam = new Parameter().name("version").in("query").required(true).schema(versionSchema);
		operation.setParameters(List.of(versionParam));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/api/users/list", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode versionNode = schema.get("properties").get("version");
		assertThat(versionNode.get("type").asText()).isEqualTo("string");
		assertThat(versionNode.get("default").asText()).isEqualTo("1.0");
		assertThat(versionNode.has("enum")).isTrue();
		assertThat(versionNode.get("enum")).hasSize(2);
		assertThat(versionNode.get("enum").get(0).asText()).isEqualTo("1.0");
		assertThat(versionNode.get("enum").get(1).asText()).isEqualTo("v2");
	}

	/**
	 * Test that enum and default values keep their JSON type instead of becoming strings.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testEnumAndDefaultKeepTheirJsonType() throws Exception {
		Operation operation = new Operation();
		IntegerSchema sizeSchema = new IntegerSchema();
		sizeSchema.setEnum(List.of(10, 20, 50));
		sizeSchema.setDefault(20);
		Parameter sizeParam = new Parameter().name("size").in("query").schema(sizeSchema);
		StringSchema statusSchema = new StringSchema();
		statusSchema.setNullable(true);
		statusSchema.setEnum(Arrays.asList("OPEN", null));
		Parameter statusParam = new Parameter().name("status").in("query").schema(statusSchema);
		BooleanSchema activeSchema = new BooleanSchema();
		activeSchema.setDefault(true);
		Parameter activeParam = new Parameter().name("active").in("query").schema(activeSchema);
		operation.setParameters(List.of(sizeParam, statusParam, activeParam));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/api/orders", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode sizeNode = schema.get("properties").get("size");
		assertThat(sizeNode.get("type").asText()).isEqualTo("integer");
		assertThat(sizeNode.get("enum")).hasSize(3);
		assertThat(sizeNode.get("enum").get(0).isIntegralNumber()).isTrue();
		assertThat(sizeNode.get("enum").get(0).asInt()).isEqualTo(10);
		assertThat(sizeNode.get("default").isIntegralNumber()).isTrue();
		assertThat(sizeNode.get("default").asInt()).isEqualTo(20);

		JsonNode statusNode = schema.get("properties").get("status");
		assertThat(statusNode.get("enum")).hasSize(2);
		assertThat(statusNode.get("enum").get(0).asText()).isEqualTo("OPEN");
		assertThat(statusNode.get("enum").get(1).isNull()).isTrue();

		JsonNode activeNode = schema.get("properties").get("active");
		assertThat(activeNode.get("default").isBoolean()).isTrue();
		assertThat(activeNode.get("default").asBoolean()).isTrue();
	}

	/**
	 * Test that declared path parameters are not duplicated by undeclared path variable
	 * detection.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testDeclaredPathParamsNotDuplicated() throws Exception {
		Operation operation = new Operation();
		Parameter pathParam = new Parameter().name("id").in("path").required(true).schema(new StringSchema());
		operation.setParameters(List.of(pathParam));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/users/{id}", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		assertThat(schema.get("properties").has("id")).isTrue();
		int idCount = 0;
		for (JsonNode req : schema.get("required")) {
			if ("id".equals(req.asText())) {
				idCount++;
			}
		}
		assertThat(idCount).isEqualTo(1);
	}

	/**
	 * Test that response description is built from an array of $ref schema.
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testResponseDescriptionArrayOfRef() {
		Components components = new Components();
		Schema<Object> userSchema = new Schema<>();
		userSchema.setType("object");
		userSchema.setProperties(
				Map.of("id", new Schema<>().type("integer"), "name", new StringSchema(), "email", new StringSchema()));
		components.addSchemas("UserDTOv1", userSchema);

		Schema<?> itemsRef = new Schema<>();
		itemsRef.set$ref("#/components/schemas/UserDTOv1");
		Schema<Object> arraySchema = new Schema<>();
		arraySchema.setType("array");
		arraySchema.setItems(itemsRef);

		MediaType mediaType = new MediaType().schema(arraySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		ApiResponse apiResponse = new ApiResponse().description("OK").content(content);
		ApiResponses responses = new ApiResponses();
		responses.addApiResponse("200", apiResponse);

		Operation operation = new Operation();
		operation.setResponses(responses);

		String description = OpenApiSchemaConverter.buildResponseDescription(operation, components);
		assertThat(description).startsWith("Returns an array of UserDTOv1");
		assertThat(description).contains("id");
		assertThat(description).contains("name");
		assertThat(description).contains("email");
	}

	/**
	 * Test that response description handles oneOf schemas.
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testResponseDescriptionOneOf() {
		Components components = new Components();
		Schema<Object> v1Schema = new Schema<>();
		v1Schema.setType("object");
		v1Schema.setProperties(Map.of("id", new Schema<>().type("integer"), "name", new StringSchema()));
		components.addSchemas("V1", v1Schema);

		Schema<Object> v2Schema = new Schema<>();
		v2Schema.setType("object");
		v2Schema.setProperties(Map.of("id", new Schema<>().type("integer"), "firstName", new StringSchema()));
		components.addSchemas("V2", v2Schema);

		Schema<?> ref1 = new Schema<>();
		ref1.set$ref("#/components/schemas/V1");
		Schema<?> ref2 = new Schema<>();
		ref2.set$ref("#/components/schemas/V2");
		Schema<Object> oneOfSchema = new Schema<>();
		oneOfSchema.setOneOf(List.of(ref1, ref2));

		MediaType mediaType = new MediaType().schema(oneOfSchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		ApiResponse apiResponse = new ApiResponse().description("OK").content(content);
		ApiResponses responses = new ApiResponses();
		responses.addApiResponse("200", apiResponse);

		Operation operation = new Operation();
		operation.setResponses(responses);

		String description = OpenApiSchemaConverter.buildResponseDescription(operation, components);
		assertThat(description).startsWith("Returns ");
		assertThat(description).contains("V1");
		assertThat(description).contains("V2");
		assertThat(description).contains(" or ");
	}

	/**
	 * Test that response description returns empty string when no responses.
	 */
	@Test
	void testResponseDescriptionEmptyWhenNoResponses() {
		Operation operation = new Operation();
		String description = OpenApiSchemaConverter.buildResponseDescription(operation, null);
		assertThat(description).isEmpty();
	}

	/**
	 * Test that nested object properties are recursively converted with full type info.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testRecursiveNestedObjectConversion() throws Exception {
		Operation operation = new Operation();
		Schema<Object> addressSchema = new Schema<>();
		addressSchema.setType("object");
		addressSchema
			.setProperties(Map.of("street", new StringSchema().description("Street name"), "zip", new StringSchema()));

		Schema<Object> bodySchema = new Schema<>();
		bodySchema.setType("object");
		bodySchema.setProperties(Map.of("name", new StringSchema(), "address", addressSchema));

		MediaType mediaType = new MediaType().schema(bodySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode addressNode = schema.get("properties").get("body").get("properties").get("address");
		assertThat(addressNode.get("type").asText()).isEqualTo("object");
		assertThat(addressNode.has("properties")).isTrue();
		assertThat(addressNode.get("properties").has("street")).isTrue();
		assertThat(addressNode.get("properties").get("street").get("type").asText()).isEqualTo("string");
		assertThat(addressNode.get("properties").get("street").get("description").asText()).isEqualTo("Street name");
		assertThat(addressNode.get("properties").has("zip")).isTrue();
	}

	/**
	 * Test that $ref schemas in nested properties are resolved and recursively converted.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testRefInNestedPropertiesResolved() throws Exception {
		Components components = new Components();
		Schema<Object> addressSchema = new Schema<>();
		addressSchema.setType("object");
		addressSchema.setProperties(Map.of("city", new StringSchema(), "country", new StringSchema()));
		components.addSchemas("Address", addressSchema);

		Schema<?> addressRef = new Schema<>();
		addressRef.set$ref("#/components/schemas/Address");

		Schema<Object> bodySchema = new Schema<>();
		bodySchema.setType("object");
		bodySchema.setProperties(Map.of("name", new StringSchema(), "address", addressRef));

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(bodySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode addressNode = schema.get("properties").get("body").get("properties").get("address");
		assertThat(addressNode.get("type").asText()).isEqualTo("object");
		assertThat(addressNode.has("properties")).isTrue();
		assertThat(addressNode.get("properties").has("city")).isTrue();
		assertThat(addressNode.get("properties").has("country")).isTrue();
	}

	/**
	 * Test that array items with $ref are resolved and recursively converted.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testArrayItemsRefResolved() throws Exception {
		Components components = new Components();
		Schema<Object> itemSchema = new Schema<>();
		itemSchema.setType("object");
		itemSchema.setProperties(Map.of("id", new IntegerSchema(), "label", new StringSchema()));
		components.addSchemas("Item", itemSchema);

		Schema<?> itemRef = new Schema<>();
		itemRef.set$ref("#/components/schemas/Item");
		Schema<Object> arraySchema = new Schema<>();
		arraySchema.setType("array");
		arraySchema.setItems(itemRef);

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(arraySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyItems = schema.get("properties").get("body").get("items");
		assertThat(bodyItems.get("type").asText()).isEqualTo("object");
		assertThat(bodyItems.has("properties")).isTrue();
		assertThat(bodyItems.get("properties").has("id")).isTrue();
		assertThat(bodyItems.get("properties").has("label")).isTrue();
	}

	/**
	 * Test that the required array from nested object schemas is preserved.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testNestedRequiredArrayPreserved() throws Exception {
		Schema<Object> bodySchema = new Schema<>();
		bodySchema.setType("object");
		bodySchema.setProperties(Map.of("name", new StringSchema(), "email", new StringSchema()));
		bodySchema.setRequired(List.of("name", "email"));

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(bodySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.has("required")).isTrue();
		assertThat(bodyNode.get("required")).hasSize(2);

		boolean nameRequired = false;
		boolean emailRequired = false;
		for (JsonNode req : bodyNode.get("required")) {
			if ("name".equals(req.asText())) {
				nameRequired = true;
			}
			if ("email".equals(req.asText())) {
				emailRequired = true;
			}
		}
		assertThat(nameRequired).isTrue();
		assertThat(emailRequired).isTrue();
	}

	/**
	 * Test that allOf schemas are merged into a single object with combined properties.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testAllOfMergedIntoSingleObject() throws Exception {
		Components components = new Components();
		Schema<Object> baseSchema = new Schema<>();
		baseSchema.setType("object");
		baseSchema.setProperties(Map.of("id", new IntegerSchema()));
		baseSchema.setRequired(List.of("id"));
		components.addSchemas("Base", baseSchema);

		Schema<Object> extSchema = new Schema<>();
		extSchema.setType("object");
		extSchema.setProperties(Map.of("name", new StringSchema()));
		extSchema.setRequired(List.of("name"));
		components.addSchemas("Extension", extSchema);

		Schema<?> ref1 = new Schema<>();
		ref1.set$ref("#/components/schemas/Base");
		Schema<?> ref2 = new Schema<>();
		ref2.set$ref("#/components/schemas/Extension");
		Schema<Object> allOfSchema = new Schema<>();
		allOfSchema.setAllOf(List.of(ref1, ref2));

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(allOfSchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.get("type").asText()).isEqualTo("object");
		assertThat(bodyNode.get("properties").has("id")).isTrue();
		assertThat(bodyNode.get("properties").has("name")).isTrue();

		// Check merged required
		boolean idRequired = false;
		boolean nameRequired = false;
		for (JsonNode req : bodyNode.get("required")) {
			if ("id".equals(req.asText())) {
				idRequired = true;
			}
			if ("name".equals(req.asText())) {
				nameRequired = true;
			}
		}
		assertThat(idRequired).isTrue();
		assertThat(nameRequired).isTrue();
	}

	/**
	 * Test that oneOf schemas produce a JSON Schema oneOf array in input schema.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testOneOfInInputSchema() throws Exception {
		Components components = new Components();
		Schema<Object> catSchema = new Schema<>();
		catSchema.setType("object");
		catSchema.setProperties(Map.of("meow", new StringSchema()));
		components.addSchemas("Cat", catSchema);

		Schema<Object> dogSchema = new Schema<>();
		dogSchema.setType("object");
		dogSchema.setProperties(Map.of("bark", new StringSchema()));
		components.addSchemas("Dog", dogSchema);

		Schema<?> ref1 = new Schema<>();
		ref1.set$ref("#/components/schemas/Cat");
		Schema<?> ref2 = new Schema<>();
		ref2.set$ref("#/components/schemas/Dog");
		Schema<Object> oneOfSchema = new Schema<>();
		oneOfSchema.setOneOf(List.of(ref1, ref2));

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(oneOfSchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.has("oneOf")).isTrue();
		assertThat(bodyNode.get("oneOf")).hasSize(2);
		assertThat(bodyNode.get("oneOf").get(0).get("properties").has("meow")).isTrue();
		assertThat(bodyNode.get("oneOf").get(1).get("properties").has("bark")).isTrue();
	}

	/**
	 * Test that circular references are detected and broken with a simple object type.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testCircularReferenceDetection() throws Exception {
		Components components = new Components();

		// Create a self-referencing schema: Node { name, child -> Node }
		Schema<Object> nodeSchema = new Schema<>();
		nodeSchema.setType("object");
		Schema<?> selfRef = new Schema<>();
		selfRef.set$ref("#/components/schemas/Node");
		Map<String, Schema> nodeProps = new LinkedHashMap<>();
		nodeProps.put("name", new StringSchema());
		nodeProps.put("child", selfRef);
		nodeSchema.setProperties(nodeProps);
		components.addSchemas("Node", nodeSchema);

		Schema<?> bodyRef = new Schema<>();
		bodyRef.set$ref("#/components/schemas/Node");

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(bodyRef);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		// First level should have properties
		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.get("type").asText()).isEqualTo("object");
		assertThat(bodyNode.get("properties").has("name")).isTrue();
		assertThat(bodyNode.get("properties").has("child")).isTrue();

		// The child (circular) should just be { "type": "object" }
		JsonNode childNode = bodyNode.get("properties").get("child");
		assertThat(childNode.get("type").asText()).isEqualTo("object");
		assertThat(childNode.has("properties")).isFalse();
	}

	/**
	 * Test that several properties referencing the same component are all expanded and
	 * not mistaken for circular references.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testSiblingReferencesToSameSchemaAreExpanded() throws Exception {
		Components components = new Components();

		Schema<Object> commonSchema = new Schema<>();
		commonSchema.setType("object");
		Map<String, Schema> commonProps = new LinkedHashMap<>();
		commonProps.put("street", new StringSchema());
		commonSchema.setProperties(commonProps);
		components.addSchemas("Common", commonSchema);

		Schema<?> firstRef = new Schema<>();
		firstRef.set$ref("#/components/schemas/Common");
		Schema<?> secondRef = new Schema<>();
		secondRef.set$ref("#/components/schemas/Common");
		Schema<Object> personSchema = new Schema<>();
		personSchema.setType("object");
		Map<String, Schema> personProps = new LinkedHashMap<>();
		personProps.put("home", firstRef);
		personProps.put("work", secondRef);
		personSchema.setProperties(personProps);
		components.addSchemas("Person", personSchema);

		Schema<?> bodyRef = new Schema<>();
		bodyRef.set$ref("#/components/schemas/Person");
		Operation operation = new Operation();
		operation.setRequestBody(new RequestBody()
			.content(new Content().addMediaType("application/json", new MediaType().schema(bodyRef)))
			.required(true));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode properties = objectMapper.readTree(schemaJson).get("properties").get("body").get("properties");

		assertThat(properties.get("home").get("properties").has("street")).isTrue();
		assertThat(properties.get("work").get("properties").has("street")).isTrue();
	}

	/**
	 * Test that a schema reused in sibling branches is expanded everywhere while a real
	 * cycle below it is still cut off.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testSiblingReferencesStillBreakCircularReferences() throws Exception {
		Components components = new Components();

		Schema<?> selfRef = new Schema<>();
		selfRef.set$ref("#/components/schemas/Node");
		Schema<Object> nodeSchema = new Schema<>();
		nodeSchema.setType("object");
		Map<String, Schema> nodeProps = new LinkedHashMap<>();
		nodeProps.put("name", new StringSchema());
		nodeProps.put("child", selfRef);
		nodeSchema.setProperties(nodeProps);
		components.addSchemas("Node", nodeSchema);

		Schema<?> leftRef = new Schema<>();
		leftRef.set$ref("#/components/schemas/Node");
		Schema<?> rightRef = new Schema<>();
		rightRef.set$ref("#/components/schemas/Node");
		Schema<Object> treeSchema = new Schema<>();
		treeSchema.setType("object");
		Map<String, Schema> treeProps = new LinkedHashMap<>();
		treeProps.put("left", leftRef);
		treeProps.put("right", rightRef);
		treeSchema.setProperties(treeProps);
		components.addSchemas("Tree", treeSchema);

		Schema<?> bodyRef = new Schema<>();
		bodyRef.set$ref("#/components/schemas/Tree");
		Operation operation = new Operation();
		operation.setRequestBody(new RequestBody()
			.content(new Content().addMediaType("application/json", new MediaType().schema(bodyRef)))
			.required(true));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode properties = objectMapper.readTree(schemaJson).get("properties").get("body").get("properties");

		for (String branch : List.of("left", "right")) {
			JsonNode node = properties.get(branch);
			assertThat(node.get("properties").has("name")).isTrue();
			JsonNode child = node.get("properties").get("child");
			assertThat(child.get("type").asText()).isEqualTo("object");
			assertThat(child.has("properties")).isFalse();
		}
	}

	/**
	 * Test that validation constraints are correctly propagated to the JSON Schema.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testValidationConstraints() throws Exception {
		Operation operation = new Operation();
		IntegerSchema ageSchema = new IntegerSchema();
		ageSchema.setMinimum(BigDecimal.ZERO);
		ageSchema.setMaximum(BigDecimal.valueOf(150));
		ageSchema.setExclusiveMinimum(true);

		StringSchema nameSchema = new StringSchema();
		nameSchema.setMinLength(1);
		nameSchema.setMaxLength(100);
		nameSchema.setPattern("^[a-zA-Z]+$");

		Parameter ageParam = new Parameter().name("age").in("query").required(true).schema(ageSchema);
		Parameter nameParam = new Parameter().name("name").in("query").required(true).schema(nameSchema);
		operation.setParameters(List.of(ageParam, nameParam));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode ageNode = schema.get("properties").get("age");
		assertThat(ageNode.get("type").asText()).isEqualTo("integer");
		assertThat(ageNode.get("minimum").intValue()).isEqualTo(0);
		assertThat(ageNode.get("maximum").intValue()).isEqualTo(150);
		assertThat(ageNode.get("exclusiveMinimum").asBoolean()).isTrue();

		JsonNode nameNode = schema.get("properties").get("name");
		assertThat(nameNode.get("type").asText()).isEqualTo("string");
		assertThat(nameNode.get("minLength").intValue()).isEqualTo(1);
		assertThat(nameNode.get("maxLength").intValue()).isEqualTo(100);
		assertThat(nameNode.get("pattern").asText()).isEqualTo("^[a-zA-Z]+$");
	}

	/**
	 * Test that nullable schemas produce a type array with "null".
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testNullableHandling() throws Exception {
		Operation operation = new Operation();
		StringSchema nullableSchema = new StringSchema();
		nullableSchema.setNullable(true);
		Parameter param = new Parameter().name("nickname").in("query").required(false).schema(nullableSchema);
		operation.setParameters(List.of(param));

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode nicknameNode = schema.get("properties").get("nickname");
		assertThat(nicknameNode.get("type").isArray()).isTrue();
		assertThat(nicknameNode.get("type").get(0).asText()).isEqualTo("string");
		assertThat(nicknameNode.get("type").get(1).asText()).isEqualTo("null");
	}

	/**
	 * Test that OpenAPI 3.1 request body properties retain every declared type.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testOpenApi31TypeArraysInRequestBody() throws Exception {
		Operation operation = Json31.mapper().readValue("""
				{
				  "requestBody": {
				    "content": {
				      "application/json": {
				        "schema": {
				          "type": "object",
				          "properties": {
				            "content": { "type": ["string", "null"] },
				            "label": { "type": ["integer", "string"] }
				          }
				        }
				      }
				    }
				  }
				}
				""", Operation.class);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/notes", operation, null);
		JsonNode properties = objectMapper.readTree(schemaJson).at("/properties/body/properties");

		assertThat(properties.at("/content/type").isArray()).isTrue();
		assertThat(properties.at("/content/type")).extracting(JsonNode::asText)
			.containsExactlyInAnyOrder("string", "null");
		assertThat(properties.at("/label/type").isArray()).isTrue();
		assertThat(properties.at("/label/type")).extracting(JsonNode::asText)
			.containsExactlyInAnyOrder("integer", "string");
	}

	/**
	 * Test that anyOf schemas produce a JSON Schema anyOf array in input schema.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testAnyOfInInputSchema() throws Exception {
		Components components = new Components();
		Schema<Object> s1 = new Schema<>();
		s1.setType("object");
		s1.setProperties(Map.of("x", new IntegerSchema()));
		components.addSchemas("S1", s1);

		Schema<Object> s2 = new Schema<>();
		s2.setType("object");
		s2.setProperties(Map.of("y", new IntegerSchema()));
		components.addSchemas("S2", s2);

		Schema<?> ref1 = new Schema<>();
		ref1.set$ref("#/components/schemas/S1");
		Schema<?> ref2 = new Schema<>();
		ref2.set$ref("#/components/schemas/S2");
		Schema<Object> anyOfSchema = new Schema<>();
		anyOfSchema.setAnyOf(List.of(ref1, ref2));

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(anyOfSchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.has("anyOf")).isTrue();
		assertThat(bodyNode.get("anyOf")).hasSize(2);
		assertThat(bodyNode.get("anyOf").get(0).get("properties").has("x")).isTrue();
		assertThat(bodyNode.get("anyOf").get(1).get("properties").has("y")).isTrue();
	}

	/**
	 * Test that the properties and required names of every ancestor are kept when a schema
	 * of an allOf is itself an allOf, as generated for several levels of inheritance.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testNestedAllOfKeepsPropertiesOfAllAncestors() throws Exception {
		Components components = new Components();
		components.addSchemas("Animal",
				new Schema<>().addProperty("name", new StringSchema()).addRequiredItem("name"));
		components.addSchemas("Dog", new Schema<>().addAllOfItem(new Schema<>().$ref("#/components/schemas/Animal"))
			.addAllOfItem(new Schema<>().addProperty("breed", new StringSchema())));
		components.addSchemas("Puppy", new Schema<>().addAllOfItem(new Schema<>().$ref("#/components/schemas/Dog"))
			.addAllOfItem(new Schema<>().addProperty("ageInWeeks", new IntegerSchema()))
			.addRequiredItem("ageInWeeks"));

		JsonNode bodyNode = bodyNode(new Schema<>().$ref("#/components/schemas/Puppy"), components);

		assertThat(bodyNode.get("properties").propertyNames()).containsExactly("name", "breed", "ageInWeeks");
		assertThat(bodyNode.get("required").valueStream().map(JsonNode::asString)).containsExactly("name",
				"ageInWeeks");
	}

	/**
	 * Test that a required name declared next to an allOf is kept.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testRequiredNextToAllOfIsKept() throws Exception {
		Components components = new Components();
		components.addSchemas("Base", new Schema<>().addProperty("id", new StringSchema()));
		Schema<?> schema = new Schema<>().addAllOfItem(new Schema<>().$ref("#/components/schemas/Base"))
			.addAllOfItem(new Schema<>().addProperty("name", new StringSchema()))
			.addRequiredItem("name");

		JsonNode bodyNode = bodyNode(schema, components);

		assertThat(bodyNode.get("required").valueStream().map(JsonNode::asString)).containsExactly("name");
	}

	/**
	 * Test that schemas whose allOf refer to each other do not recurse endlessly.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testCircularAllOfIsMergedOnce() throws Exception {
		Components components = new Components();
		components.addSchemas("A", new Schema<>().addAllOfItem(new Schema<>().$ref("#/components/schemas/B"))
			.addProperty("a", new StringSchema()));
		components.addSchemas("B", new Schema<>().addAllOfItem(new Schema<>().$ref("#/components/schemas/A"))
			.addProperty("b", new StringSchema()));

		JsonNode bodyNode = bodyNode(new Schema<>().$ref("#/components/schemas/A"), components);

		assertThat(bodyNode.get("properties").propertyNames()).containsExactlyInAnyOrder("a", "b");
	}

	/**
	 * Test that a single-member allOf wrapping a non-object $ref (such as an OAS 3.0
	 * nullable or documented enum $ref) preserves the referenced type, enum values,
	 * description and nullability instead of collapsing to an empty object.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testSingleMemberAllOfRefPreservesEnumNullabilityAndDescription() throws Exception {
		Components components = new Components();
		StringSchema statusSchema = new StringSchema();
		statusSchema.setEnum(List.of("NEW", "PAID"));
		components.addSchemas("Status", statusSchema);

		Schema<?> nullableStatus = new Schema<>().nullable(true)
			.description("Order status")
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Status"));
		Schema<?> documentedStatus = new Schema<>().description("Default status")
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Status"));

		Schema<?> body = new Schema<>().type("object")
			.addProperty("status", nullableStatus)
			.addProperty("defaultStatus", documentedStatus);

		JsonNode properties = bodyNode(body, components).get("properties");

		JsonNode statusNode = properties.get("status");
		assertThat(statusNode.get("type").isArray()).isTrue();
		assertThat(statusNode.get("type")).extracting(JsonNode::asString).containsExactly("string", "null");
		assertThat(statusNode.get("enum")).hasSize(3);
		assertThat(statusNode.get("enum").get(0).asString()).isEqualTo("NEW");
		assertThat(statusNode.get("enum").get(1).asString()).isEqualTo("PAID");
		assertThat(statusNode.get("enum").get(2).isNull()).isTrue();
		assertThat(statusNode.get("description").asString()).isEqualTo("Order status");
		assertThat(statusNode.has("properties")).isFalse();

		JsonNode defaultStatusNode = properties.get("defaultStatus");
		assertThat(defaultStatusNode.get("type").asString()).isEqualTo("string");
		assertThat(defaultStatusNode.get("enum")).extracting(JsonNode::asString).containsExactly("NEW", "PAID");
		assertThat(defaultStatusNode.get("description").asString()).isEqualTo("Default status");
	}

	/**
	 * Test that a single-member allOf wrapping an object or map $ref preserves
	 * nullability, description, required fields and additionalProperties.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testSingleMemberAllOfRefPreservesObjectNullabilityAndAdditionalProperties() throws Exception {
		Components components = new Components();
		components.addSchemas("Address", new Schema<>().type("object")
			.addProperty("city", new StringSchema())
			.addRequiredItem("city"));
		Schema<Object> metadataSchema = new Schema<>().type("object");
		metadataSchema.setAdditionalProperties(new IntegerSchema());
		components.addSchemas("Metadata", metadataSchema);

		Schema<?> nullableAddress = new Schema<>().nullable(true)
			.description("Shipping address")
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Address"));
		Schema<?> nullableMetadata = new Schema<>().nullable(true)
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Metadata"));

		Schema<?> body = new Schema<>().type("object")
			.addProperty("address", nullableAddress)
			.addProperty("metadata", nullableMetadata);

		JsonNode properties = bodyNode(body, components).get("properties");

		JsonNode addressNode = properties.get("address");
		assertThat(addressNode.get("type")).extracting(JsonNode::asString).containsExactly("object", "null");
		assertThat(addressNode.get("properties").has("city")).isTrue();
		assertThat(addressNode.get("required")).extracting(JsonNode::asString).containsExactly("city");
		assertThat(addressNode.get("description").asString()).isEqualTo("Shipping address");

		JsonNode metadataNode = properties.get("metadata");
		assertThat(metadataNode.get("type")).extracting(JsonNode::asString).containsExactly("object", "null");
		assertThat(metadataNode.get("additionalProperties").get("type").asString()).isEqualTo("integer");
	}

	/**
	 * Test that a single-member allOf wrapper referencing a circular schema breaks the
	 * cycle while retaining nullability and description.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testSingleMemberAllOfRefHandlesCircularReference() throws Exception {
		Components components = new Components();
		Schema<?> parentRef = new Schema<>().nullable(true)
			.description("Parent node")
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Node"));
		components.addSchemas("Node",
				new Schema<>().type("object").addProperty("name", new StringSchema()).addProperty("parent", parentRef));

		JsonNode bodyNode = bodyNode(new Schema<>().$ref("#/components/schemas/Node"), components);

		JsonNode parentNode = bodyNode.get("properties").get("parent");
		assertThat(parentNode.get("type")).extracting(JsonNode::asString).containsExactly("object", "null");
		assertThat(parentNode.get("description").asString()).isEqualTo("Parent node");
		assertThat(parentNode.has("properties")).isFalse();
	}

	/**
	 * Test that a multi-member allOf with nullable true emits a nullable object type.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testMultiMemberAllOfPreservesNullability() throws Exception {
		Components components = new Components();
		components.addSchemas("Base", new Schema<>().type("object").addProperty("id", new IntegerSchema()));

		Schema<?> nullableChild = new Schema<>().nullable(true)
			.description("Optional child")
			.addAllOfItem(new Schema<>().$ref("#/components/schemas/Base"))
			.addAllOfItem(new Schema<>().type("object").addProperty("name", new StringSchema()));

		JsonNode bodyNode = bodyNode(nullableChild, components);

		assertThat(bodyNode.get("type")).extracting(JsonNode::asString).containsExactly("object", "null");
		assertThat(bodyNode.get("properties").propertyNames()).containsExactly("id", "name");
		assertThat(bodyNode.get("description").asString()).isEqualTo("Optional child");
	}

	/**
	 * Test that oneOf and anyOf schemas preserve description and OAS 3.0 nullability
	 * without duplicating an existing OAS 3.1 null branch.
	 * @throws Exception if JSON parsing fails
	 */
	@Test
	void testOneOfAndAnyOfPreserveNullabilityAndDescription() throws Exception {
		Components components = new Components();
		components.addSchemas("First", new Schema<>().type("object").addProperty("a", new StringSchema()));
		components.addSchemas("Second", new Schema<>().type("object").addProperty("b", new IntegerSchema()));

		Schema<?> oas30NullableOneOf = new Schema<>().nullable(true)
			.description("Polymorphic choice")
			.oneOf(List.of(new Schema<>().$ref("#/components/schemas/First"),
					new Schema<>().$ref("#/components/schemas/Second")));
		Schema<?> oas31NullableOneOf = new Schema<>().nullable(true)
			.description("OAS 3.1 nullable object")
			.oneOf(List.of(new Schema<>().$ref("#/components/schemas/First"), new Schema<>().type("null")));
		Schema<?> oas30NullableAnyOf = new Schema<>().nullable(true)
			.description("Any choice")
			.anyOf(List.of(new Schema<>().$ref("#/components/schemas/First"),
					new Schema<>().$ref("#/components/schemas/Second")));

		Schema<?> body = new Schema<>().type("object")
			.addProperty("choice", oas30NullableOneOf)
			.addProperty("oas31Choice", oas31NullableOneOf)
			.addProperty("anyChoice", oas30NullableAnyOf);

		JsonNode properties = bodyNode(body, components).get("properties");

		JsonNode choiceNode = properties.get("choice");
		assertThat(choiceNode.get("description").asString()).isEqualTo("Polymorphic choice");
		assertThat(choiceNode.get("oneOf")).hasSize(3);
		assertThat(choiceNode.get("oneOf").get(2).get("type").asString()).isEqualTo("null");

		JsonNode oas31ChoiceNode = properties.get("oas31Choice");
		assertThat(oas31ChoiceNode.get("description").asString()).isEqualTo("OAS 3.1 nullable object");
		assertThat(oas31ChoiceNode.get("oneOf")).hasSize(2);
		assertThat(oas31ChoiceNode.get("oneOf").get(1).get("type").asString()).isEqualTo("null");

		JsonNode anyChoiceNode = properties.get("anyChoice");
		assertThat(anyChoiceNode.get("description").asString()).isEqualTo("Any choice");
		assertThat(anyChoiceNode.get("anyOf")).hasSize(3);
		assertThat(anyChoiceNode.get("anyOf").get(2).get("type").asString()).isEqualTo("null");
	}

	/**
	 * Converts an operation with the given request body schema.
	 * @param bodySchema the request body schema
	 * @param components the components
	 * @return the converted body schema
	 * @throws Exception if JSON parsing fails
	 */
	private JsonNode bodyNode(Schema<?> bodySchema, Components components) throws Exception {
		Content content = new Content().addMediaType("application/json", new MediaType().schema(bodySchema));
		Operation operation = new Operation().requestBody(new RequestBody().content(content));
		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, components);
		return objectMapper.readTree(schemaJson).get("properties").get("body");
	}

	/**
	 * Test that minItems and maxItems constraints are applied to array schemas.
	 * @throws Exception if JSON parsing fails
	 */
	@SuppressWarnings("unchecked")
	@Test
	void testArrayValidationConstraints() throws Exception {
		Schema<Object> arraySchema = new Schema<>();
		arraySchema.setType("array");
		arraySchema.setItems(new StringSchema());
		arraySchema.setMinItems(1);
		arraySchema.setMaxItems(10);

		Operation operation = new Operation();
		MediaType mediaType = new MediaType().schema(arraySchema);
		Content content = new Content().addMediaType("application/json", mediaType);
		RequestBody requestBody = new RequestBody().content(content).required(true);
		operation.setRequestBody(requestBody);

		String schemaJson = OpenApiSchemaConverter.buildInputSchema("/test", operation, null);
		JsonNode schema = objectMapper.readTree(schemaJson);

		JsonNode bodyNode = schema.get("properties").get("body");
		assertThat(bodyNode.get("type").asText()).isEqualTo("array");
		assertThat(bodyNode.get("minItems").intValue()).isEqualTo(1);
		assertThat(bodyNode.get("maxItems").intValue()).isEqualTo(10);
		assertThat(bodyNode.get("items").get("type").asText()).isEqualTo("string");
	}

}
