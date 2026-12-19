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

package org.springdoc.core.extractor;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.nio.charset.Charset;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.swagger.v3.core.util.PrimitiveType;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springdoc.core.utils.SchemaUtils;

import org.springframework.core.GenericTypeResolver;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.lang.Nullable;

import static org.springdoc.core.utils.Constants.DOT;

/**
 * The type Method parameter pojo extractor.
 *
 * @author bnasslahsen, michael.clarke
 */
public class MethodParameterPojoExtractor {

	/**
	 * The Schema utils.
	 */
	private final SchemaUtils schemaUtils;
	
	/**
	 * The constant SIMPLE_TYPE_PREDICATES.
	 */
	private static final List<Predicate<Class<?>>> SIMPLE_TYPE_PREDICATES = new ArrayList<>();

	/**
	 * The constant SIMPLE_TYPES.
	 */
	private static final Set<Class<?>> SIMPLE_TYPES = new HashSet<>();

	static {
		SIMPLE_TYPES.add(CharSequence.class);
		SIMPLE_TYPES.add(Optional.class);
		SIMPLE_TYPES.add(OptionalInt.class);
		SIMPLE_TYPES.add(OptionalLong.class);
		SIMPLE_TYPES.add(OptionalDouble.class);
		SIMPLE_TYPES.add(AtomicLong.class);
		SIMPLE_TYPES.add(AtomicInteger.class);
		SIMPLE_TYPES.add(Charset.class);

		SIMPLE_TYPES.add(Map.class);
		SIMPLE_TYPES.add(Iterable.class);
		SIMPLE_TYPES.add(Duration.class);
		SIMPLE_TYPES.add(LocalTime.class);
		SIMPLE_TYPES.add(LocalDateTime.class);
		SIMPLE_TYPES.add(LocalDate.class);
		SIMPLE_TYPES.add(YearMonth.class);
		SIMPLE_TYPES.add(MonthDay.class);
		SIMPLE_TYPES.add(Year.class);
		SIMPLE_TYPES.add(Class.class);
		SIMPLE_TYPES.add(Period.class);
		SIMPLE_TYPES.add(OffsetTime.class);
		SIMPLE_TYPES.add(ZoneOffset.class);
		SIMPLE_TYPES.add(TimeZone.class);

		SIMPLE_TYPE_PREDICATES.add(Class::isPrimitive);
		SIMPLE_TYPE_PREDICATES.add(Class::isEnum);
		SIMPLE_TYPE_PREDICATES.add(Class::isArray);
		SIMPLE_TYPE_PREDICATES.add(MethodParameterPojoExtractor::isSwaggerPrimitiveType);
		SIMPLE_TYPE_PREDICATES.add(aClass -> aClass.getName().startsWith("org.codehaus.groovy.reflection"));
	}

	/**
	 * Instantiates a new Method parameter pojo extractor.
	 *
	 * @param schemaUtils the schema utils
	 */
	public MethodParameterPojoExtractor(SchemaUtils schemaUtils) {
		this.schemaUtils = schemaUtils;
	}

	/**
	 * Extract from stream.
	 *
	 * @param clazz the clazz
	 * @return the stream
	 */
	Stream<MethodParameter> extractFrom(Class<?> clazz) {
		return extractFrom(clazz, "", true, null);
	}

	/**
	 * Extract from stream. The fields of the type that are declared as a type variable are resolved
	 * against the type arguments, at any depth of the class hierarchy of the type.
	 *
	 * @param type the parameterized type of the parameter object
	 * @return the stream
	 */
	Stream<MethodParameter> extractFrom(Type type) {
		ResolvableType ownerType = ResolvableType.forType(type);
		Class<?> clazz = ownerType.resolve();
		if (clazz == null)
			return Stream.empty();
		return extractFrom(clazz, "", true, ownerType.hasUnresolvableGenerics() ? null : ownerType);
	}

	/**
	 * Extract from stream.
	 *
	 * @param clazz           the clazz
	 * @param fieldNamePrefix the field name prefix
	 * @param parentRequired  whether the field that hold the class currently being inspected was required or optional
	 * @param ownerType       the parameterized type of the class currently being inspected, or {@code null} when it is not parameterized
	 * @return the stream
	 */
	private Stream<MethodParameter> extractFrom(Class<?> clazz, String fieldNamePrefix, boolean parentRequired, @Nullable ResolvableType ownerType) {
		Map<String, PropertyDescriptor> propertyDescriptorMap;
		try {
			propertyDescriptorMap = Arrays.stream(Introspector.getBeanInfo(clazz).getPropertyDescriptors())
					.collect(Collectors.toMap(PropertyDescriptor::getName, pd -> pd, (a, b) -> a));
		}
		catch (IntrospectionException e) {
			propertyDescriptorMap = Collections.emptyMap();
		}
		Map<String, PropertyDescriptor> finalPropertyDescriptorMap = propertyDescriptorMap;
		return allFieldsOf(clazz).stream()
				.filter(field -> !field.getType().equals(clazz))
				.flatMap(f -> fromGetterOfField(clazz, f, fieldNamePrefix, parentRequired, finalPropertyDescriptorMap, ownerType))
				.filter(Objects::nonNull);
	}

	/**
	 * From getter of field stream.
	 *
	 * @param paramClass      the param class
	 * @param field           the field
	 * @param fieldNamePrefix the field name prefix
	 * @param parentRequired  whether the field that holds the class currently being examined was required or optional
	 * @param ownerType       the parameterized type of the class currently being examined, or {@code null} when it is not parameterized
	 * @return the stream
	 */
	private Stream<MethodParameter> fromGetterOfField(Class<?> paramClass, Field field, String fieldNamePrefix, boolean parentRequired, Map<String, PropertyDescriptor> propertyDescriptorMap, @Nullable ResolvableType ownerType) {
		Type boundType = boundType(field, ownerType);
		Class<?> type = boundType != null ? ResolvableType.forType(boundType).resolve() : extractType(paramClass, field);

		if (Objects.isNull(type))
			return Stream.empty();

		if (isSimpleType(type))
			return fromSimpleClass(paramClass, field, fieldNamePrefix, parentRequired, propertyDescriptorMap, boundType);
		else {
			Parameter parameter = field.getAnnotation(Parameter.class);
			Schema schema = field.getAnnotation(Schema.class);
			boolean visible = SchemaUtils.swaggerVisible(schema, parameter);
			if (!visible) {
				return Stream.empty();
			}
			String prefix = fieldNamePrefix + resolveName(parameter, schema).orElse(field.getName()) + DOT;
			boolean fieldRequired = this.schemaUtils.fieldRequired(field, schema, parameter);
			return extractFrom(type, prefix, parentRequired && fieldRequired, boundType != null ? ResolvableType.forType(boundType) : null);
		}
	}

	/**
	 * The type bound to the type variable the field is declared with, or {@code null} when the field is not
	 * declared as a type variable, or when the class that declares it is not declared with a parameterized type.
	 *
	 * @param field     the field
	 * @param ownerType the parameterized type of the class currently being examined
	 * @return the bound type, or {@code null}
	 */
	@Nullable
	private static Type boundType(Field field, @Nullable ResolvableType ownerType) {
		if (ownerType == null || !(field.getGenericType() instanceof TypeVariable<?>)
			|| !(ownerType.as(field.getDeclaringClass()).getType() instanceof ParameterizedType declaringType))
			return null;
		TypeVariable<?>[] typeParameters = field.getDeclaringClass().getTypeParameters();
		Type[] typeArguments = declaringType.getActualTypeArguments();
		Map<TypeVariable, Type> typeVariableMap = new HashMap<>();
		for (int i = 0; i < typeParameters.length; i++)
			typeVariableMap.put(typeParameters[i], typeArguments[i]);
		Type boundType = GenericTypeResolver.resolveType(field.getGenericType(), typeVariableMap);
		if (boundType instanceof WildcardType)
			return null;
		return boundType;
	}

	private static Optional<String> resolveName(Parameter parameter, Schema schema) {
		if (parameter != null) {
			return resolveNameFromParameter(parameter);
		}
		if (schema != null) {
			return resolveNameFromSchema(schema);
		}
		return Optional.empty();
	}

	private static Optional<String> resolveNameFromParameter(Parameter parameter) {
		if (parameter.name().isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(parameter.name());
	}

	private static Optional<String> resolveNameFromSchema(Schema schema) {
		if (schema.name().isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(schema.name());
	}

	/**
	 * Extract the type
	 *
	 * @param paramClass the param class
	 * @param field      the field
	 * @return The revoled type or null if it was not a reifiable type
	 */
	private static Class<?> extractType(Class<?> paramClass, Field field) {
		Class<?> type = field.getType();
		if (field.getGenericType() instanceof TypeVariable<?>) {
			Type fieldType = GenericTypeResolver.resolveType(field.getGenericType(), paramClass);

			if (fieldType instanceof Class<?>)
				type = (Class<?>) fieldType;
			else    // This is the case for not reifiable types
				type = null;
		}

		return type;
	}

	/**
	 * From simple class stream.
	 *
	 * @param paramClass      the param class
	 * @param field           the field
	 * @param fieldNamePrefix the field name prefix
	 * @param boundType       the type bound to the type variable the field is declared with, or {@code null}
	 * @return the stream
	 */
	private Stream<MethodParameter> fromSimpleClass(Class<?> paramClass, Field field, String fieldNamePrefix, boolean parentRequired, Map<String, PropertyDescriptor> propertyDescriptorMap, @Nullable Type boundType) {
		Annotation[] fieldAnnotations = field.getDeclaredAnnotations();
		Parameter parameter = field.getAnnotation(Parameter.class);
		Schema schema = field.getAnnotation(Schema.class);
		boolean fieldRequired = this.schemaUtils.fieldRequired(field, schema, parameter);

		boolean paramRequired = parentRequired && fieldRequired;
		if (paramClass.getSuperclass() != null && paramClass.isRecord()) {
			return Stream.of(paramClass.getRecordComponents())
					.filter(d -> d.getName().equals(field.getName()))
					.map(RecordComponent::getAccessor)
					.map(method -> new MethodParameter(method, -1))
					.map(methodParameter -> DelegatingMethodParameter.changeContainingClass(methodParameter, paramClass))
					.map(param -> new DelegatingMethodParameter(param, fieldNamePrefix + field.getName(), fieldAnnotations, param.getMethodAnnotations(), true, field, !paramRequired, boundType));
		}
		else {
			PropertyDescriptor pd = propertyDescriptorMap.get(field.getName());
			if (pd == null || pd.getReadMethod() == null)
				return Stream.of();
			MethodParameter methodParameter = new MethodParameter(pd.getReadMethod(), -1);
			methodParameter = DelegatingMethodParameter.changeContainingClass(methodParameter, paramClass);
			return Stream.of(new DelegatingMethodParameter(methodParameter, fieldNamePrefix + field.getName(), fieldAnnotations, methodParameter.getMethodAnnotations(), true, field, !paramRequired, boundType));
		}
	}

	/**
	 * All fields of list. include parent fields
	 *
	 * @param clazz the clazz
	 * @return the list
	 */
	private static List<Field> allFieldsOf(Class<?> clazz) {
		List<Field> fields = new ArrayList<>();
		do {
			fields.addAll(Arrays.asList(clazz.getDeclaredFields()));
			clazz = clazz.getSuperclass();
		} while (clazz != null);
		return fields;
	}

	/**
	 * Is simple type boolean.
	 *
	 * @param clazz the clazz
	 * @return the boolean
	 */
	static boolean isSimpleType(Class<?> clazz) {
		return SIMPLE_TYPE_PREDICATES.stream().anyMatch(p -> p.test(clazz)) ||
				SIMPLE_TYPES.stream().anyMatch(c -> c.isAssignableFrom(clazz));
	}

	/**
	 * Is swagger primitive type boolean.
	 *
	 * @param clazz the clazz
	 * @return the boolean
	 */
	public static boolean isSwaggerPrimitiveType(Class<?> clazz) {
		PrimitiveType primitiveType = PrimitiveType.fromType(clazz);
		return primitiveType != null;
	}

	/**
	 * Add simple type predicate.
	 *
	 * @param predicate the predicate
	 */
	public static void addSimpleTypePredicate(Predicate<Class<?>> predicate) {
		SIMPLE_TYPE_PREDICATES.add(predicate);
	}

	/**
	 * Add simple types.
	 *
	 * @param classes the classes
	 */
	public static void addSimpleTypes(Class<?>... classes) {
		SIMPLE_TYPES.addAll(List.of(classes));
	}

	/**
	 * Remove simple types.
	 *
	 * @param classes the classes
	 */
	public static void removeSimpleTypes(Class<?>... classes) {
		SIMPLE_TYPES.removeAll(List.of(classes));
	}

}
