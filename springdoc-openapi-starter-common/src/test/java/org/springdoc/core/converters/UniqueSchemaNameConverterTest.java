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

package org.springdoc.core.converters;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.annotation.JsonView;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.converter.ModelConverterContextImpl;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.customizers.JavaNullablePropertyCustomizer;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.core.io.Resource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the schema names of types that swagger-core gives the same name.
 *
 * @author ppuetsch
 * @author bnasslahsen
 */
class UniqueSchemaNameConverterTest {

	private final ModelConverterContext context = newContext();

	private final Logger logger = (Logger) LoggerFactory.getLogger(UniqueSchemaNameConverter.class);

	private final ListAppender<ILoggingEvent> warnings = new ListAppender<>();

	@BeforeEach
	void captureWarnings() {
		warnings.start();
		logger.addAppender(warnings);
	}

	@AfterEach
	void releaseWarnings() {
		logger.detachAppender(warnings);
	}

	private List<String> warnings() {
		return warnings.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
	}

	private static ModelConverterContext newContext() {
		ObjectMapperProvider objectMapperProvider = new ObjectMapperProvider(new SpringDocConfigProperties());
		ModelConverters converters = new ModelConverters(true);
		converters.addConverter(new UniqueSchemaNameConverter(objectMapperProvider));
		converters.addConverter(new PolymorphicModelConverter(objectMapperProvider));
		converters.addConverter(new JavaNullablePropertyCustomizer(objectMapperProvider));
		return new ModelConverterContextImpl(converters.getConverters());
	}

	private Map<String, Schema> schemasOf(Type... types) {
		for (Type type : types)
			context.resolve(new AnnotatedType(type).resolveAsRef(true));
		return context.getDefinedModels();
	}

	@Test
	void keepsNamesWithoutConflict() {
		assertThat(schemasOf(Orders.Order.class, Orders.Order.class)).containsOnlyKeys("Order", "Address", "Status");
	}

	@Test
	void qualifiesTheNameOfTheSecondType() {
		Map<String, Schema> schemas = schemasOf(Orders.Order.class, Tickets.Ticket.class);

		assertThat(schemas).containsOnlyKeys("Order", "Address", "Status", "Ticket", "TicketsAddress", "TicketsStatus");
		assertThat(schemas.get("Status").getEnum()).containsExactly("NEW", "PAID");
		assertThat(schemas.get("TicketsStatus").getEnum()).containsExactly("OPEN", "CLOSED");
		assertThat(schemas.get("Address").getProperties()).containsOnlyKeys("street");
		assertThat(schemas.get("TicketsAddress").getProperties()).containsOnlyKeys("email");
		assertThat(warnings()).hasSize(2)
			.anySatisfy(warning -> assertThat(warning).startsWith("Schema name 'Status' is already used by ")
				.contains("Orders$Status: ")
				.endsWith("Tickets$Status is documented as 'TicketsStatus'"));
	}

	@Test
	void warnsOnceForEachRenamedType() {
		schemasOf(Orders.Order.class, Tickets.Ticket.class, Tickets.Ticket.class, Tickets.Status.class);

		assertThat(warnings()).hasSize(2);
	}

	@Test
	void refersToTheSchemaOfItsOwnType() {
		Map<String, Schema> ticket = schemasOf(Orders.Order.class, Tickets.Ticket.class).get("Ticket").getProperties();

		assertThat(ticket.get("status").get$ref()).isEqualTo("#/components/schemas/TicketsStatus");
		assertThat(ticket.get("history").getItems().get$ref()).isEqualTo("#/components/schemas/TicketsStatus");
		assertThat(ticket.get("address").get$ref()).isEqualTo("#/components/schemas/TicketsAddress");
	}

	@Test
	void namesGenericTypesAfterTheirUniqueArguments() {
		Type orderStatuses = new ParameterizedTypeReference<Box<Orders.Status>>() {
		}.getType();
		Type ticketStatuses = new ParameterizedTypeReference<Box<Tickets.Status>>() {
		}.getType();
		Type ticketStatusLists = new ParameterizedTypeReference<Box<List<Tickets.Status>>>() {
		}.getType();

		assertThat(schemasOf(orderStatuses, ticketStatuses, ticketStatusLists)).containsOnlyKeys("BoxStatus", "Status",
				"BoxTicketsStatus", "BoxListTicketsStatus", "TicketsStatus");
	}

	@Test
	void separatesTheTypesOfAGenericTypeWithADeclaredName() {
		Type texts = new ParameterizedTypeReference<Named<String>>() {
		}.getType();
		Type numbers = new ParameterizedTypeReference<Named<Integer>>() {
		}.getType();

		Map<String, Schema> schemas = schemasOf(texts, numbers);

		assertThat(schemas).hasSize(2).containsKey("Custom");
		assertThat(schemas.values())
			.extracting(schema -> ((Schema<?>) schema.getProperties().get("value")).getTypes().iterator().next())
			.containsExactlyInAnyOrder("string", "integer");
	}

	@Test
	void keepsTheNameDeclaredOnTheClass() {
		assertThat(schemasOf(Orders.Declared.class, Tickets.Declared.class, Tickets.Declared.class))
			.containsOnlyKeys("Item");
		assertThat(warnings()).singleElement()
			.satisfies(warning -> assertThat(warning).startsWith("Schema name 'Item' declared on ")
				.contains("Tickets$Declared is already used by ")
				.endsWith("Orders$Declared: give one of them another name"));
	}

	@Test
	void keepsJsonValueTypesInline() {
		Map<String, Schema> schemas = schemasOf(Orders.Coded.class, Tickets.Coded.class);

		assertThat(schemas).containsOnlyKeys("Coded", "TicketsCoded");
		Schema<?> code = (Schema<?>) schemas.get("TicketsCoded").getProperties().get("code");
		assertThat(code.get$ref()).isNull();
		assertThat(code.getTypes()).containsExactly("string");
		assertThat(warnings()).singleElement()
			.satisfies(warning -> assertThat(warning).contains("'Coded'").endsWith("'TicketsCoded'"));
	}

	@Test
	void doesNotReserveNameForInlineEnums() {
		Map<String, Schema> schemas = schemasOf(Orders.InlineEnumHolder.class, Billing.PlainStatus.class);

		assertThat(schemas).containsOnlyKeys("InlineEnumHolder", "PlainStatus");
		assertThat(warnings()).isEmpty();
	}

	@Test
	void doesNotWarnForTwoInlineEnums() {
		Map<String, Schema> schemas = schemasOf(Orders.InlineEnumHolder.class, Shipping.InlineEnumHolder.class);

		assertThat(schemas).containsOnlyKeys("InlineEnumHolder", "ShippingInlineEnumHolder");
		assertThat(warnings()).singleElement()
			.satisfies(warning -> assertThat(warning).contains("'InlineEnumHolder'")
				.endsWith("'ShippingInlineEnumHolder'"));
	}

	@Test
	void doesNotReserveNameForJsonValueType() {
		Map<String, Schema> schemas = schemasOf(Orders.Coded.class, Billing.Code.class);

		assertThat(schemas).containsOnlyKeys("Coded", "Code");
		assertThat(warnings()).isEmpty();
	}

	@Test
	void doesNotReserveNameForInlineEnumTypeArgument() {
		Type orderBox = new ParameterizedTypeReference<Box<Orders.PlainStatus>>() {
		}.getType();

		Map<String, Schema> schemas = schemasOf(orderBox, Billing.PlainStatus.class);

		assertThat(schemas).containsOnlyKeys("BoxPlainStatus", "PlainStatus");
		assertThat(warnings()).isEmpty();
	}

	@Test
	void doesNotCollideRecursiveGenericTypeWithItself() {
		Type treeNode = new ParameterizedTypeReference<TreeNode<?>>() {
		}.getType();

		Map<String, Schema> schemas = schemasOf(treeNode);

		assertThat(schemas).containsOnlyKeys("TreeNodeObject");
		assertThat(warnings()).isEmpty();
	}

	@Test
	void keepsDeclaredNameWhenUsedAsGenericTypeArgument() {
		Type orderBox = new ParameterizedTypeReference<Box<Orders.Declared>>() {
		}.getType();
		Type ticketBox = new ParameterizedTypeReference<Box<Tickets.Declared>>() {
		}.getType();

		Map<String, Schema> schemas = schemasOf(orderBox, ticketBox);

		assertThat(schemas).containsKey("Item").doesNotContainKeys("TicketsItem", "BoxTicketsItem");
		assertThat(warnings()).anySatisfy(warning -> assertThat(warning).startsWith("Schema name 'Item' declared on ")
			.contains("Tickets$Declared is already used by ")
			.endsWith("Orders$Declared: give one of them another name"));
	}

	@Test
	void qualifiesJsonViewSchemasWithoutRollingBack() throws NoSuchMethodException {
		JsonView publicView = Views.class.getDeclaredMethod("publicView").getAnnotation(JsonView.class);

		context.resolve(new AnnotatedType(Orders.Address.class).resolveAsRef(true).jsonViewAnnotation(publicView));
		context.resolve(new AnnotatedType(Tickets.Address.class).resolveAsRef(true).jsonViewAnnotation(publicView));

		assertThat(context.getDefinedModels()).containsOnlyKeys("Address_Public", "TicketsAddress_Public");
		assertThat(warnings()).singleElement()
			.satisfies(warning -> assertThat(warning).contains("'Address'").endsWith("'TicketsAddress'"));
	}

	@Test
	void runsAfterReplacementAndFileConvertersWhenRegisteredWithHighestPrecedence() throws NoSuchMethodException {
		Order order = AnnotatedElementUtils.findMergedAnnotation(
				SpringDocConfiguration.class.getDeclaredMethod("uniqueSchemaNameConverter", ObjectMapperProvider.class),
				Order.class);
		assertThat(order).isNotNull();
		assertThat(order.value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);

		ObjectMapperProvider objectMapperProvider = new ObjectMapperProvider(new SpringDocConfigProperties());
		ModelConverters converters = new ModelConverters(true);
		// Simulate ModelConverterRegistrar order: @Order(HIGHEST_PRECEDENCE) added first -> runs last before ModelResolver
		converters.addConverter(new UniqueSchemaNameConverter(objectMapperProvider));
		converters.addConverter(new AdditionalModelsConverter(objectMapperProvider));
		converters.addConverter(new FileSupportConverter(objectMapperProvider));
		ModelConverterContext orderedContext = new ModelConverterContextImpl(converters.getConverters());

		AdditionalModelsConverter.replaceWithClass(SourceA.class, Orders.Address.class);
		AdditionalModelsConverter.replaceWithClass(SourceB.class, Tickets.Address.class);
		AdditionalModelsConverter.replaceWithSchema(Orders.Money.class, new StringSchema());
		try {
			orderedContext.resolve(new AnnotatedType(SourceA.class).resolveAsRef(true));
			orderedContext.resolve(new AnnotatedType(SourceB.class).resolveAsRef(true));
			orderedContext.resolve(new AnnotatedType(Orders.Money.class).resolveAsRef(true));
			orderedContext.resolve(new AnnotatedType(Tickets.Money.class).resolveAsRef(true));
			orderedContext.resolve(new AnnotatedType(Resource.class).resolveAsRef(true));
			orderedContext.resolve(new AnnotatedType(Tickets.Resource.class).resolveAsRef(true));

			Map<String, Schema> schemas = orderedContext.getDefinedModels();
			assertThat(schemas).containsOnlyKeys("Address", "TicketsAddress", "Money", "Resource");
			assertThat(schemas.get("Address").getProperties()).containsOnlyKeys("street");
			assertThat(schemas.get("TicketsAddress").getProperties()).containsOnlyKeys("email");
			assertThat(warnings()).singleElement()
				.satisfies(warning -> assertThat(warning).contains("'Address'").endsWith("'TicketsAddress'"));
		}
		finally {
			AdditionalModelsConverter.removeFromClassMap(SourceA.class);
			AdditionalModelsConverter.removeFromClassMap(SourceB.class);
			AdditionalModelsConverter.removeFromSchemaMap(Orders.Money.class);
		}
	}

	@Test
	void marksTheNullablePropertiesOfAQualifiedPolymorphicType() {
		Map<String, Schema> schemas = schemasOf(Orders.Event.class, Tickets.Event.class);

		Schema<?> note = (Schema<?>) schemas.get("TicketsEvent").getProperties().get("note");
		assertThat(note.getTypes()).containsExactlyInAnyOrder("string", "null");
	}

	@Test
	void startsAgainForEachDescription() {
		schemasOf(Orders.Address.class);

		ModelConverterContext otherDescription = newContext();
		otherDescription.resolve(new AnnotatedType(Tickets.Address.class));

		assertThat(otherDescription.getDefinedModels()).containsOnlyKeys("Address");
	}

	record Box<T>(T content) {
	}

	static class TreeNode<T extends TreeNode<T>> {

		public T parent;

	}

	record SourceA(String a) {
	}

	record SourceB(String b) {
	}

	interface Views {

		interface Public {
		}

		@JsonView(Public.class)
		void publicView();

	}

	@io.swagger.v3.oas.annotations.media.Schema(name = "Custom")
	record Named<T>(T value) {
	}

	interface Orders {

		@io.swagger.v3.oas.annotations.media.Schema(enumAsRef = true)
		enum Status {

			NEW, PAID

		}

		enum PlainStatus {

			NEW, PAID

		}

		record InlineEnumHolder(PlainStatus status) {
		}

		record Address(String street) {
		}

		record Money(long cents) {
		}

		record Order(Status status, List<Status> history, Address address) {
		}

		record Code(@JsonValue String value) {
		}

		record Coded(Code code) {
		}

		@io.swagger.v3.oas.annotations.media.Schema(name = "Item")
		record Declared(String order) {
		}

		@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
		@JsonSubTypes(@JsonSubTypes.Type(Paid.class))
		interface Event {

			@Nullable String getNote();

		}

		record Paid(@Nullable String getNote) implements Event {
		}

	}

	interface Tickets {

		@io.swagger.v3.oas.annotations.media.Schema(enumAsRef = true)
		enum Status {

			OPEN, CLOSED

		}

		record Address(String email) {
		}

		record Money(String amount, String currency) {
		}

		record Resource(String id, String url) {
		}

		record Ticket(Status status, List<Status> history, Address address) {
		}

		record Code(@JsonValue String value) {
		}

		record Coded(Code code) {
		}

		@io.swagger.v3.oas.annotations.media.Schema(name = "Item")
		record Declared(String ticket) {
		}

		@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
		@JsonSubTypes(@JsonSubTypes.Type(Closed.class))
		interface Event {

			@Nullable String getNote();

		}

		record Closed(@Nullable String getNote) implements Event {
		}

	}

	interface Billing {

		record PlainStatus(String code, String message) {
		}

		record Code(String id, String label) {
		}

	}

	interface Shipping {

		enum PlainStatus {

			DRAFT, SENT

		}

		record InlineEnumHolder(PlainStatus status) {
		}

	}

}
