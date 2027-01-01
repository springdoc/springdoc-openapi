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
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.converter.ModelConverterContextImpl;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springdoc.core.customizers.JavaNullablePropertyCustomizer;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.providers.ObjectMapperProvider;

import org.springframework.core.ParameterizedTypeReference;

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

	@io.swagger.v3.oas.annotations.media.Schema(name = "Custom")
	record Named<T>(T value) {
	}

	interface Orders {

		@io.swagger.v3.oas.annotations.media.Schema(enumAsRef = true)
		enum Status {

			NEW, PAID

		}

		record Address(String street) {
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

}
