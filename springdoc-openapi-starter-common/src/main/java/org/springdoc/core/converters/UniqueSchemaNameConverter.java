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
import java.util.Arrays;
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

import com.fasterxml.jackson.annotation.JsonView;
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
		if (type == null || type.getType() == null)
			return chain.next().resolve(type, context, chain);
		JavaType javaType = _mapper.constructType(type.getType());
		if (javaType == null || !hasSchemaName(javaType) || isNamedByUsage(type))
			return chain.next().resolve(type, context, chain);

		Map<String, JavaType> owners = ownersByContext.computeIfAbsent(context, key -> new HashMap<>());
		String declaredName = declaredName(javaType);
		JavaType owner = declaredName == null ? null : owners.get(declaredName);
		if (owner != null && !owner.getRawClass().equals(javaType.getRawClass())) {
			Schema<?> resolved = chain.next().resolve(type, context, chain);
			if (isDefined(context, type, declaredName) && !isInlined(resolved, type, declaredName)
					&& keptByContext.computeIfAbsent(context, key -> new HashSet<>()).add(javaType))
				LOGGER.warn("Schema name '{}' declared on {} is already used by {}: give one of them another name",
						declaredName, javaType.toCanonical(), owner.toCanonical());
			return resolved;
		}

		String defaultName = declaredName != null ? declaredName : _typeName(javaType);
		List<Claim> provisionalClaims = new ArrayList<>();
		String uniqueName = uniqueName(javaType, defaultName, owners, provisionalClaims, context, type);
		String originalName = type.getName();
		boolean renamed = !uniqueName.equals(defaultName);
		if (renamed)
			type.setName(uniqueName);

		boolean completed = false;
		try {
			Schema<?> resolved = chain.next().resolve(type, context, chain);
			completed = true;
			return resolved;
		}
		finally {
			if (!completed) {
				for (Claim claim : provisionalClaims)
					owners.remove(claim.candidate(), claim.javaType());
				if (renamed)
					type.setName(originalName);
			}
			else {
				for (Claim claim : provisionalClaims) {
					if (!claim.existedBefore() && isDefined(context, type, claim.candidate())) {
						if (claim.renamedFrom() != null && claim.conflictOwner() != null)
							LOGGER.warn("Schema name '{}' is already used by {}: {} is documented as '{}'",
									claim.renamedFrom(), claim.conflictOwner().toCanonical(),
									claim.javaType().toCanonical(), claim.candidate());
					}
					else {
						owners.remove(claim.candidate(), claim.javaType());
					}
				}
				if (renamed && !isDefined(context, type, uniqueName))
					type.setName(originalName);
			}
		}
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
	 * schema even when {@link AnnotatedType#isSkipSchemaName()} skips usage-site names on
	 * properties.
	 * @param javaType the java type
	 * @return the name, or null if none is declared
	 */
	private static String declaredName(JavaType javaType) {
		io.swagger.v3.oas.annotations.media.Schema declared = AnnotationsUtils
			.getSchemaDeclaredAnnotation(javaType.getRawClass());
		return declared != null && !declared.name().isEmpty() ? declared.name() : null;
	}

	/**
	 * Finds the first name that is free or already belongs to the type, and provisionally
	 * reserves it until downstream resolution confirms a component schema is defined.
	 * @param javaType the java type
	 * @param defaultName the default name
	 * @param owners the type owning each name
	 * @param provisionalClaims claims made during this resolution to commit or roll back
	 * @param context the converter context
	 * @param type the annotated type being resolved
	 * @return the name
	 */
	private String uniqueName(JavaType javaType, String defaultName, Map<String, JavaType> owners,
			List<Claim> provisionalClaims, ModelConverterContext context, AnnotatedType type) {
		String name = nameWithUniqueArguments(javaType, defaultName, owners, provisionalClaims, context, type);
		Iterator<String> candidates = Stream
			.of(Stream.of(name), qualifiedNames(javaType.getRawClass(), name), numberedNames(name))
			.flatMap(names -> names)
			.iterator();
		while (true) {
			String candidate = candidates.next();
			JavaType owner = owners.putIfAbsent(candidate, javaType);
			if (owner == null) {
				JavaType conflictOwner = candidate.equals(name) ? null : owners.get(name);
				provisionalClaims.add(new Claim(candidate, javaType, conflictOwner == null ? null : name, conflictOwner,
						isDefined(context, type, candidate)));
				return candidate;
			}
			if (sameType(owner, javaType))
				return candidate;
		}
	}

	/**
	 * Whether two Jackson types represent the same Java type, including recursive generic
	 * bindings whose {@link Object#equals} differs from their resolved form.
	 * @param first the first type
	 * @param second the second type
	 * @return the boolean
	 */
	private static boolean sameType(JavaType first, JavaType second) {
		return first.equals(second) || (first.getRawClass().equals(second.getRawClass())
				&& first.toCanonical().equals(second.toCanonical()));
	}

	/**
	 * Whether a component schema with the given name (or its {@link JsonView}-decorated
	 * variant) is defined in the context.
	 * @param context the converter context
	 * @param type the annotated type
	 * @param name the undecorated schema name
	 * @return the boolean
	 */
	private static boolean isDefined(ModelConverterContext context, AnnotatedType type, String name) {
		Map<String, Schema> definedModels = context.getDefinedModels();
		return definedModels.containsKey(name) || definedModels.containsKey(decoratedName(type, name));
	}

	/**
	 * Whether the resolved schema is an inline primitive/enum rather than a component
	 * schema or reference.
	 * @param resolved the resolved schema
	 * @param type the annotated type
	 * @param name the undecorated schema name
	 * @return the boolean
	 */
	private static boolean isInlined(Schema<?> resolved, AnnotatedType type, String name) {
		if (resolved == null)
			return true;
		if (resolved.get$ref() != null || resolved.getProperties() != null || resolved.getAllOf() != null
				|| resolved.getOneOf() != null || resolved.getAnyOf() != null)
			return false;
		String resolvedName = resolved.getName();
		return !name.equals(resolvedName) && !decoratedName(type, name).equals(resolvedName);
	}

	/**
	 * Decorates the schema name with {@link JsonView} suffixes matching swagger-core's
	 * {@code ModelResolver.decorateModelName}.
	 * @param type the annotated type
	 * @param name the undecorated schema name
	 * @return the decorated schema name
	 */
	private static String decoratedName(AnnotatedType type, String name) {
		JsonView jsonView = type.getJsonViewAnnotation();
		if (jsonView == null || jsonView.value().length == 0)
			return name;
		String views = Arrays.stream(jsonView.value())
			.map(Class::getSimpleName)
			.collect(Collectors.joining("-or-"));
		return name + "_" + views;
	}

	/**
	 * Replaces the names of the type arguments in the name of a generic type when they
	 * are not the default ones: {@code Page<com.example.tickets.Status>} becomes
	 * {@code PageTicketsStatus} along with {@code TicketsStatus}.
	 * @param javaType the java type
	 * @param defaultName the default name
	 * @param owners the type owning each name
	 * @param provisionalClaims claims made during this resolution to commit or roll back
	 * @param context the converter context
	 * @param type the annotated type being resolved
	 * @return the name
	 */
	private String nameWithUniqueArguments(JavaType javaType, String defaultName, Map<String, JavaType> owners,
			List<Claim> provisionalClaims, ModelConverterContext context, AnnotatedType type) {
		List<JavaType> arguments = javaType.getBindings().getTypeParameters();
		List<String> defaultNames = arguments.stream().map(_typeNameResolver::nameForType).toList();
		List<String> uniqueNames = IntStream.range(0, arguments.size())
			.mapToObj(index -> uniqueArgumentName(arguments.get(index), defaultNames.get(index), owners,
					provisionalClaims, context, type))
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
	 * @param provisionalClaims claims made during this resolution to commit or roll back
	 * @param context the converter context
	 * @param type the annotated type being resolved
	 * @return the name
	 */
	private String uniqueArgumentName(JavaType argument, String defaultName, Map<String, JavaType> owners,
			List<Claim> provisionalClaims, ModelConverterContext context, AnnotatedType type) {
		if (!hasSchemaName(argument))
			return nameWithUniqueArguments(argument, defaultName, owners, provisionalClaims, context, type);
		String declared = declaredName(argument);
		if (declared != null) {
			JavaType owner = owners.get(declared);
			if (owner != null && !owner.getRawClass().equals(argument.getRawClass()))
				return declared;
		}
		return uniqueName(argument, defaultName, owners, provisionalClaims, context, type);
	}

	private record Claim(String candidate, JavaType javaType, String renamedFrom, JavaType conflictOwner,
			boolean existedBefore) {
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
