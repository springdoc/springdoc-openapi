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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.jackson.AbstractModelConverter;
import io.swagger.v3.core.util.AnnotationsUtils;
import io.swagger.v3.core.util.ReflectionUtils;
import io.swagger.v3.oas.models.media.Schema;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.providers.ObjectMapperProvider;
import tools.jackson.databind.JavaType;

import org.springframework.util.ClassUtils;

/**
 * Gives types that share a schema name, for example two enums with the same simple name
 * in different packages, a schema each instead of letting the last one replace the
 * others.
 * <p>
 * The first type resolved within a description keeps its name. The name of any other type
 * is prefixed with its enclosing classes, then its packages, innermost first, until it is
 * unique: {@code com.example.tickets.Status} becomes {@code TicketsStatus}, and a warning
 * is logged. Names given where a type is used, with the {@code name} of
 * {@link io.swagger.v3.oas.annotations.media.Schema}, are left alone, and so is a name
 * declared on a class with it: when another class already uses that name, only a warning
 * is logged.
 *
 * @author ppuetsch
 */
public class UniqueSchemaNameConverter extends AbstractModelConverter {

	/**
	 * The constant LOGGER.
	 */
	private static final Logger LOGGER = LoggerFactory.getLogger(UniqueSchemaNameConverter.class);

	/**
	 * The type owning each schema name, per context: a context lives as long as the
	 * generation of one description, so that groups do not influence each other.
	 */
	private final Map<ModelConverterContext, Map<String, JavaType>> ownersByContext = Collections
		.synchronizedMap(new WeakHashMap<>());

	/**
	 * The types whose declared name is kept although another class uses it, per context,
	 * so that the warning is logged once per description.
	 */
	private final Map<ModelConverterContext, Set<JavaType>> keptByContext = Collections
		.synchronizedMap(new WeakHashMap<>());

	/**
	 * Instantiates a new Unique schema name converter.
	 * @param objectMapperProvider the object mapper provider
	 */
	public UniqueSchemaNameConverter(ObjectMapperProvider objectMapperProvider) {
		super(objectMapperProvider.jsonMapper());
	}

	@Override
	public Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
		if (!chain.hasNext())
			return null;
		JavaType javaType = _mapper.constructType(type.getType());
		if (hasSchemaName(javaType) && !isNamedByUsage(type)) {
			Map<String, JavaType> owners = ownersByContext.computeIfAbsent(context, key -> new HashMap<>());
			String declaredName = declaredName(type, javaType);
			JavaType owner = declaredName == null ? null : owners.get(declaredName);
			if (owner != null && !owner.getRawClass().equals(javaType.getRawClass())) {
				if (keptByContext.computeIfAbsent(context, key -> new HashSet<>()).add(javaType))
					LOGGER.warn("Schema name '{}' declared on {} is already used by {}: give one of them another name",
							declaredName, javaType.toCanonical(), owner.toCanonical());
			}
			else {
				String defaultName = declaredName != null ? declaredName : _typeName(javaType);
				String uniqueName = uniqueName(javaType, defaultName, owners);
				if (!uniqueName.equals(defaultName))
					type.setName(uniqueName);
			}
		}
		return chain.next().resolve(type, context, chain);
	}

	/**
	 * Whether swagger-core derives a schema name from the type.
	 * @param javaType the java type
	 * @return the boolean
	 */
	private static boolean hasSchemaName(JavaType javaType) {
		return javaType.isEnumType() || !ReflectionUtils.isSystemType(javaType);
	}

	/**
	 * Whether the schema name comes from the place the type is used at, or from another
	 * type replacing it there.
	 * @param type the type
	 * @return the boolean
	 */
	private static boolean isNamedByUsage(AnnotatedType type) {
		if (StringUtils.isNotBlank(type.getName()))
			return true;
		io.swagger.v3.oas.annotations.media.Schema usage = type.getCtxAnnotations() == null ? null
				: AnnotationsUtils.getSchemaAnnotation(type.getCtxAnnotations());
		if (usage == null)
			return false;
		boolean named = !type.isSkipSchemaName() && !usage.name().isEmpty();
		boolean replaced = !type.isSkipOverride() && !Void.class.equals(usage.implementation());
		return named || replaced;
	}

	/**
	 * The name declared on the class with the {@code name} of
	 * {@link io.swagger.v3.oas.annotations.media.Schema}, which swagger-core gives to the
	 * schema.
	 * @param type the type
	 * @param javaType the java type
	 * @return the name, or null if none is declared
	 */
	private static String declaredName(AnnotatedType type, JavaType javaType) {
		io.swagger.v3.oas.annotations.media.Schema declared = AnnotationsUtils
			.getSchemaDeclaredAnnotation(javaType.getRawClass());
		boolean namedByAnnotation = !type.isSkipSchemaName() && declared != null && !declared.name().isEmpty();
		return namedByAnnotation ? declared.name() : null;
	}

	/**
	 * Finds the first name that is free or already belongs to the type, and reserves it.
	 * A warning is logged when the type is given another name than its own.
	 * @param javaType the java type
	 * @param defaultName the default name
	 * @param owners the type owning each name
	 * @return the name
	 */
	private String uniqueName(JavaType javaType, String defaultName, Map<String, JavaType> owners) {
		String name = nameWithUniqueArguments(javaType, defaultName, owners);
		Iterator<String> candidates = Stream
			.of(Stream.of(name), qualifiedNames(javaType.getRawClass(), name), numberedNames(name))
			.flatMap(names -> names)
			.iterator();
		while (true) {
			String candidate = candidates.next();
			JavaType owner = owners.putIfAbsent(candidate, javaType);
			if (owner == null && !candidate.equals(name))
				LOGGER.warn("Schema name '{}' is already used by {}: {} is documented as '{}'", name,
						owners.get(name).toCanonical(), javaType.toCanonical(), candidate);
			if (owner == null || owner.equals(javaType))
				return candidate;
		}
	}

	/**
	 * Replaces the names of the type arguments in the name of a generic type when they
	 * are not the default ones: {@code Page<com.example.tickets.Status>} becomes
	 * {@code PageTicketsStatus} along with {@code TicketsStatus}.
	 * @param javaType the java type
	 * @param defaultName the default name
	 * @param owners the type owning each name
	 * @return the name
	 */
	private String nameWithUniqueArguments(JavaType javaType, String defaultName, Map<String, JavaType> owners) {
		List<JavaType> arguments = javaType.getBindings().getTypeParameters();
		List<String> defaultNames = arguments.stream().map(_typeNameResolver::nameForType).toList();
		List<String> uniqueNames = IntStream.range(0, arguments.size())
			.mapToObj(index -> uniqueArgumentName(arguments.get(index), defaultNames.get(index), owners))
			.toList();
		if (uniqueNames.equals(defaultNames))
			return defaultName;
		String rawName = _typeNameResolver.nameForType(_mapper.constructType(javaType.getRawClass()));
		return rawName + uniqueNames.stream().map(StringUtils::capitalize).collect(Collectors.joining());
	}

	/**
	 * The unique name of a type argument. The arguments of a container are looked at, but
	 * the container itself, for example a list, has no schema whose name could be taken.
	 * @param argument the type argument
	 * @param defaultName the default name
	 * @param owners the type owning each name
	 * @return the name
	 */
	private String uniqueArgumentName(JavaType argument, String defaultName, Map<String, JavaType> owners) {
		return hasSchemaName(argument) ? uniqueName(argument, defaultName, owners)
				: nameWithUniqueArguments(argument, defaultName, owners);
	}

	/**
	 * The name prefixed with more and more of the enclosing classes and packages of the
	 * class.
	 * @param rawClass the raw class
	 * @param name the name
	 * @return the names
	 */
	private static Stream<String> qualifiedNames(Class<?> rawClass, String name) {
		List<String> qualifiers = new ArrayList<>();
		Class<?> enclosing = rawClass.getEnclosingClass();
		while (enclosing != null) {
			qualifiers.add(enclosing.getSimpleName());
			enclosing = enclosing.getEnclosingClass();
		}
		List<String> packages = new ArrayList<>(List.of(ClassUtils.getPackageName(rawClass).split("\\.")));
		Collections.reverse(packages);
		qualifiers.addAll(packages);

		List<String> names = new ArrayList<>();
		String qualifiedName = name;
		for (String qualifier : qualifiers) {
			qualifiedName = StringUtils.capitalize(qualifier) + qualifiedName;
			names.add(qualifiedName);
		}
		return names.stream();
	}

	/**
	 * The name followed by a number, for types that their qualified name does not tell
	 * apart.
	 * @param name the name
	 * @return the names
	 */
	private static Stream<String> numberedNames(String name) {
		return IntStream.iterate(2, number -> number + 1).mapToObj(number -> name + number);
	}

}
