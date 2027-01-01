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

package org.springdoc.core.utils;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.OverridesAttribute;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.NegativeOrZero;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.Range;
import org.springdoc.core.properties.SpringDocConfigProperties.ApiDocs.OpenApiVersion;

import org.springframework.lang.Nullable;

import static org.springdoc.core.utils.Constants.OPENAPI_ARRAY_TYPE;
import static org.springdoc.core.utils.Constants.OPENAPI_STRING_TYPE;
import static org.springdoc.core.utils.SpringDocKotlinUtils.isKotlinDeclaringClass;
import static org.springdoc.core.utils.SpringDocKotlinUtils.kotlinConstructorParamIsOptional;
import static org.springdoc.core.utils.SpringDocKotlinUtils.kotlinNullability;

/**
 * The type Validation utils.
 *
 * @author dyun
 */
public class SchemaUtils {

	/**
	 * The constant JAVA_FIELD_NULLABLE_DEFAULT.
	 */
	public static final Boolean JAVA_FIELD_NULLABLE_DEFAULT = true;

	/**
	 * The constant ANNOTATIONS_FOR_REQUIRED.
	 */
// using string litterals to support both validation-api v1 and v2
	public static final List<String> ANNOTATIONS_FOR_REQUIRED = Arrays.asList("NotNull", "NonNull", "NotBlank",
			"NotEmpty");

	/**
	 * The constant ANNOTATIONS_FOR_NULLABLE.
	 */
	public static final List<String> ANNOTATIONS_FOR_NULLABLE =
			Arrays.asList("Nullable");
	/**
	 * The constant OPTIONAL_TYPES.
	 */
	private static final Set<Class<?>> OPTIONAL_TYPES = new HashSet<>();

	/**
	 * The name of the Hibernate Validator {@link Range} constraint, which is compared by name as
	 * Hibernate Validator may not be on the classpath.
	 */
	private static final String HIBERNATE_VALIDATOR_RANGE = "org.hibernate.validator.constraints.Range";

	static {
		OPTIONAL_TYPES.add(Optional.class);
		OPTIONAL_TYPES.add(OptionalInt.class);
		OPTIONAL_TYPES.add(OptionalLong.class);
		OPTIONAL_TYPES.add(OptionalDouble.class);
	}

	/**
	 * The Kotlin utils optional.
	 */
	private final Optional<SpringDocKotlinUtils> kotlinUtilsOptional;

	/**
	 * The constructor.
	 *
	 * @param kotlinUtilsOptional the kotlin utils optional
	 */
	public SchemaUtils(Optional<SpringDocKotlinUtils> kotlinUtilsOptional) {
		this.kotlinUtilsOptional = kotlinUtilsOptional;
	}

	/**
	 * Is swagger visible.
	 *
	 * @param schema    the schema
	 * @param parameter the parameter
	 * @return the boolean
	 */
	public static boolean swaggerVisible(@Nullable io.swagger.v3.oas.annotations.media.Schema schema,
			@Nullable Parameter parameter) {
		if (parameter != null) {
			return !parameter.hidden();
		}
		if (schema != null) {
			return !schema.hidden();
		}
		return true;
	}

	/**
	 * Is swagger required. it may return {@code null} if not specified require value or
	 * mode
	 *
	 * @param schema    the schema
	 * @param parameter the parameter
	 * @return the boolean or {@code null}
	 * @see Parameter#required() Parameter#required()
	 * @see io.swagger.v3.oas.annotations.media.Schema#required() io.swagger.v3.oas.annotations.media.Schema#required()
	 * @see io.swagger.v3.oas.annotations.media.Schema#requiredMode() io.swagger.v3.oas.annotations.media.Schema#requiredMode()
	 */
	@Nullable
	public static Boolean swaggerRequired(@Nullable io.swagger.v3.oas.annotations.media.Schema schema,
			@Nullable Parameter parameter) {
		if (parameter != null && parameter.required()) {
			return true;
		}
		if (schema != null) {
			if (schema.required()
					|| schema.requiredMode() == RequiredMode.REQUIRED) {
				return true;
			}
			if (schema.requiredMode() == RequiredMode.NOT_REQUIRED) {
				return false;
			}
		}
		return null;
	}

	/**
	 * Is annotated notnull.
	 *
	 * @param annotations the field annotations
	 * @return the boolean
	 */
	public static boolean annotatedNotNull(List<Annotation> annotations) {
		Collection<String> annotationSimpleNames = annotations.stream()
				.map(annotation -> annotation.annotationType().getSimpleName())
				.collect(Collectors.toSet());
		return ANNOTATIONS_FOR_REQUIRED.stream().anyMatch(annotationSimpleNames::contains);
	}

	/**
	 * Is field nullable. java default is nullable
	 * {@link SchemaUtils#JAVA_FIELD_NULLABLE_DEFAULT}
	 *
	 * @param field the field
	 * @return the boolean
	 */
	public boolean fieldNullable(Field field) {
		// primitives cannot be null
		if (field.getType().isPrimitive()) return false;

		// Optional-like wrappers
		if (OPTIONAL_TYPES.stream().anyMatch(c -> c.isAssignableFrom(field.getType()))) {
			return true;
		}

		// @Nullable/@NotNull
		Optional<Boolean> ann = nullableFromAnnotations(field);
		if (ann.isPresent()) {
			return ann.get();
		}

		// Kotlin nullability
		if (kotlinUtilsOptional.isPresent() && isKotlinDeclaringClass(field)) {
			Optional<Boolean> kotlin = kotlinNullability(field);
			if (kotlin.isPresent()) {
				return kotlin.get();
			}
		}

		return JAVA_FIELD_NULLABLE_DEFAULT;
	}

	/**
	 * Is field required.
	 *
	 * @param field     the field
	 * @param schema    the schema
	 * @param parameter the parameter
	 * @return the boolean
	 * @see Parameter#required() Parameter#required()
	 * @see io.swagger.v3.oas.annotations.media.Schema#required() io.swagger.v3.oas.annotations.media.Schema#required()
	 * @see io.swagger.v3.oas.annotations.media.Schema#requiredMode() io.swagger.v3.oas.annotations.media.Schema#requiredMode()
	 */
	public boolean fieldRequired(Field field, io.swagger.v3.oas.annotations.media.Schema schema, Parameter parameter) {
		Boolean swagger = swaggerRequired(schema, parameter);
		if (swagger != null) return swagger;

		// Optional-like wrapper → not required
		if (OPTIONAL_TYPES.stream().anyMatch(c -> c.isAssignableFrom(field.getType()))) return false;

		// @Nullable/@NotNull
		if (hasNullableAnnotation(field) || hasNullableOnGetter(field) || hasNullableOnCtorParam(field)) {
			return false;
		}
		if (hasNotNullAnnotation(field) || hasNotNullOnGetter(field) || hasNotNullOnCtorParam(field)) {
			return true;
		}

		// Kotlin logic
		if (kotlinUtilsOptional.isPresent()  && isKotlinDeclaringClass(field)) {
			if (fieldNullable(field)) return false;
			return kotlinConstructorParamIsOptional(field)
					.map(isOptional -> !isOptional)
					.orElse(true);
		}

		// Jackson @JsonProperty(required = true)
		JsonProperty jp = getJsonProperty(field);
		return jp != null && jp.required();
	}

	/**
	 * Apply validations to schema. the annotation order effects the result of the
	 * validation.
	 *
	 * @param schema         the schema
	 * @param annotations    the annotations
	 * @param openapiVersion the openapi version
	 */
	public static void applyValidationsToSchema(Schema<?> schema, List<Annotation> annotations, String openapiVersion) {
		// A parameter documented with its content has no schema
		if (schema == null) {
			return;
		}
		boolean openApi30 = OpenApiVersion.OPENAPI_3_0.getVersion().equals(openapiVersion);
		removeComposingConstraints(annotations).forEach(anno -> {
			Class<? extends Annotation> annotationType = anno.annotationType();
			if (annotationType == Positive.class) {
				if (OpenApiVersion.OPENAPI_3_1.getVersion().equals(openapiVersion)) {
					schema.setExclusiveMinimumValue(BigDecimal.ZERO);
				}
				else {
					schema.setMinimum(BigDecimal.ZERO);
					schema.setExclusiveMinimum(true);
				}
			}
			if (annotationType == PositiveOrZero.class) {
				setInclusiveMinimum(schema, BigDecimal.ZERO, openApi30);
			}
			if (annotationType == NegativeOrZero.class) {
				setInclusiveMaximum(schema, BigDecimal.ZERO, openApi30);
			}
			if (annotationType == Negative.class) {
				if (OpenApiVersion.OPENAPI_3_1.getVersion().equals(openapiVersion)) {
					schema.setExclusiveMaximumValue(BigDecimal.ZERO);
				}
				else {
					schema.setMaximum(BigDecimal.ZERO);
					schema.setExclusiveMaximum(true);
				}
			}
			if (annotationType == Min.class) {
				setInclusiveMinimum(schema, BigDecimal.valueOf(((Min) anno).value()), openApi30);
			}
			if (annotationType == Max.class) {
				setInclusiveMaximum(schema, BigDecimal.valueOf(((Max) anno).value()), openApi30);
			}
			if (annotationType == DecimalMin.class) {
				DecimalMin min = (DecimalMin) anno;
				BigDecimal minValue = new BigDecimal(min.value());
				if (min.inclusive()) {
					setInclusiveMinimum(schema, minValue, openApi30);
				}
				else if (OpenApiVersion.OPENAPI_3_1.getVersion().equals(openapiVersion)) {
					schema.setExclusiveMinimumValue(minValue);
				}
				else {
					schema.setMinimum(minValue);
					schema.setExclusiveMinimum(true);
				}
			}
			if (annotationType == DecimalMax.class) {
				DecimalMax max = (DecimalMax) anno;
				BigDecimal maxValue = new BigDecimal(max.value());
				if (max.inclusive()) {
					setInclusiveMaximum(schema, maxValue, openApi30);
				}
				else if (OpenApiVersion.OPENAPI_3_1.getVersion().equals(openapiVersion)) {
					schema.setExclusiveMaximumValue(maxValue);
				}
				else {
					schema.setMaximum(maxValue);
					schema.setExclusiveMaximum(true);
				}
			}
			if (annotationType == Size.class) {
				Size size = (Size) anno;
				String type = schema.getType();
				if (type == null && schema.getTypes() != null && schema.getTypes().size() == 1)
					type = schema.getTypes().iterator().next();
				if (OPENAPI_ARRAY_TYPE.equals(type)) {
					schema.setMinItems(stricterMinimum(schema.getMinItems(), size.min()));
					schema.setMaxItems(stricterMaximum(schema.getMaxItems(), size.max()));
				}
				else if (OPENAPI_STRING_TYPE.equals(type)) {
					schema.setMinLength(stricterMinimum(schema.getMinLength(), size.min()));
					schema.setMaxLength(stricterMaximum(schema.getMaxLength(), size.max()));
				}
			}
			if (annotationType == Pattern.class) {
				schema.setPattern(((Pattern) anno).regexp());
			}
			if (anno.annotationType().getName().equals(HIBERNATE_VALIDATOR_RANGE)) {
				setInclusiveMinimum(schema, BigDecimal.valueOf(((Range) anno).min()), openApi30);
				setInclusiveMaximum(schema, BigDecimal.valueOf(((Range) anno).max()), openApi30);
			}
		});
		if (annotatedNotNull(annotations)) {
			String specVersion = schema.getSpecVersion().name();
			if (!"V30".equals(specVersion)) {
				schema.setNullable(false);
			}
		}
	}

	private static void setInclusiveMinimum(Schema<?> schema, BigDecimal value, boolean openApi30) {
		if (openApi30 && Boolean.TRUE.equals(schema.getExclusiveMinimum()) && schema.getMinimum() != null
				&& schema.getMinimum().compareTo(value) != 0) {
			schema.setExclusiveMinimum(null);
		}
		schema.setMinimum(value);
	}

	private static void setInclusiveMaximum(Schema<?> schema, BigDecimal value, boolean openApi30) {
		if (openApi30 && Boolean.TRUE.equals(schema.getExclusiveMaximum()) && schema.getMaximum() != null
				&& schema.getMaximum().compareTo(value) != 0) {
			schema.setExclusiveMaximum(null);
		}
		schema.setMaximum(value);
	}

	private static Integer stricterMinimum(Integer current, int minimum) {
		return current == null ? minimum : Math.max(current, minimum);
	}

	private static Integer stricterMaximum(Integer current, int maximum) {
		return current == null ? maximum : Math.min(current, maximum);
	}

	/**
	 * Whether the given annotations contain a bean-validation constraint that
	 * {@link #applyValidationsToSchema(Schema, List, String)} would apply to a schema.
	 *
	 * @param annotations the annotations
	 * @return true if at least one validation constraint is present
	 */
	public static boolean hasValidationConstraints(List<Annotation> annotations) {
		if (annotations == null) {
			return false;
		}
		return annotations.stream().anyMatch(anno -> {
			Class<? extends Annotation> type = anno.annotationType();
			return type == Positive.class || type == PositiveOrZero.class
					|| type == Negative.class || type == NegativeOrZero.class
					|| type == Min.class || type == Max.class
					|| type == DecimalMin.class || type == DecimalMax.class
					|| type == Size.class || type == Pattern.class || type.getName().equals(HIBERNATE_VALIDATOR_RANGE);
		});
	}

	/**
	 * Remove the composing constraints from the annotations. This is necessary since otherwise the annotations may
	 * default to the composing constraints' default value (dependent on the annotation ordering).
	 * An example is {@link Range} being a composed constraint for {@link Min} and {@link Max}.
	 * So {@link Min} and {@link Max} are removed to ensure that the constraint values are read from {@link Range}.
	 *
	 * @param constraintAnnotations constraint annotations
	 * @return the annotations where known composing constraints have been removed
	 */
	private static List<Annotation> removeComposingConstraints(List<Annotation> constraintAnnotations) {
		Set<Class<? extends Annotation>> composingTypes = new HashSet<>();
		for (Annotation ann : constraintAnnotations) {
			Class<? extends Annotation> type = ann.annotationType();
			List<Class<? extends Annotation>> annotationOverrides = findOverrides(ann);
			for (Annotation meta : type.getAnnotations()) {
				if (annotationOverrides.contains(meta.annotationType())) {
					composingTypes.add(meta.annotationType());
				}
			}
		}
		return constraintAnnotations.stream().filter(annotation -> !composingTypes.contains(annotation.annotationType())).toList();
	}

	/**
	 *
	 * @param annotation the composed constraint annotation
	 * @return the composing annotations that are overridden with {@link OverridesAttribute}
	 */
	private static List<Class<? extends Annotation>> findOverrides(Annotation annotation) {
		List<Class<? extends Annotation>> overriddenConstraintAnnotations = new ArrayList<>();

		Class<? extends Annotation> type = annotation.annotationType();

		for (Method method : type.getDeclaredMethods()) {
			OverridesAttribute oa = method.getAnnotation(OverridesAttribute.class);

			if (oa != null) {
				overriddenConstraintAnnotations.add(oa.constraint());
			}
		}

		return overriddenConstraintAnnotations;
	}

	/**
	 * Nullable from annotations boolean.
	 *
	 * @param field the field
	 * @return the boolean
	 */
	private static Optional<Boolean> nullableFromAnnotations(Field field) {
		if (hasNullableAnnotation(field)) return Optional.of(true);
		if (hasNotNullAnnotation(field)) return Optional.of(false);
		Method getter = findGetter(field);
		if (getter != null) {
			if (hasNullableAnnotation(getter)) return Optional.of(true);
			if (hasNotNullAnnotation(getter)) return Optional.of(false);
		}
		return Optional.empty();
	}

	/**
	 * Has nullable annotation boolean.
	 *
	 * @param el the el
	 * @return the boolean
	 */
	private static boolean hasNullableAnnotation(AnnotatedElement el) {
		if (el == null) return false;
		for (Annotation ann : el.getAnnotations()) {
			if (ANNOTATIONS_FOR_NULLABLE.contains(ann.annotationType().getSimpleName())) {
				return true;
			}
		}
		return false;
	}


	/**
	 * Has not null annotation boolean.
	 *
	 * @param el the el
	 * @return the boolean
	 */
	private static boolean hasNotNullAnnotation(AnnotatedElement el) {
		if (el == null) {
			return false;
		}
		for (Annotation ann : el.getAnnotations()) {
			String simpleName = ann.annotationType().getSimpleName();
			if (ANNOTATIONS_FOR_REQUIRED.contains(simpleName)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Has nullable on getter boolean.
	 *
	 * @param f the f
	 * @return the boolean
	 */
	private static boolean hasNullableOnGetter(Field f) {
		Method g = findGetter(f);
		return g != null && hasNullableAnnotation(g);
	}

	/**
	 * Has not null on getter boolean.
	 *
	 * @param f the f
	 * @return the boolean
	 */
	private static boolean hasNotNullOnGetter(Field f) {
		Method g = findGetter(f);
		return g != null && hasNotNullAnnotation(g);
	}

	/**
	 * Has nullable on ctor param boolean.
	 *
	 * @param f the f
	 * @return the boolean
	 */
	private static boolean hasNullableOnCtorParam(Field f) {
		return ctorParamHasAnyAnnotationSimpleName(f, ANNOTATIONS_FOR_NULLABLE);
	}

	/**
	 * Has not null on ctor param boolean.
	 *
	 * @param f the f
	 * @return the boolean
	 */
	private static boolean hasNotNullOnCtorParam(Field f) {
		return ctorParamHasAnyAnnotationSimpleName(f, ANNOTATIONS_FOR_REQUIRED);
	}

	/**
	 * Ctor param has any annotation simple name boolean.
	 *
	 * @param f           the f
	 * @param simpleNames the simple names
	 * @return the boolean
	 */
	private static boolean ctorParamHasAnyAnnotationSimpleName(Field f, Collection<String> simpleNames) {
		if (f == null || simpleNames == null || simpleNames.isEmpty()) return false;

		final String fieldName = f.getName();
		final Class<?> declaring = f.getDeclaringClass();

		try {
			for (Constructor<?> ctor : declaring.getDeclaredConstructors()) {
				java.lang.reflect.Parameter[] params = ctor.getParameters();
				for (java.lang.reflect.Parameter p : params) {
					// A) compiled with -parameters
					if (fieldName.equals(p.getName()) && paramHasAnyAnnotationSimpleName(p, simpleNames)) {
						return true;
					}
					// B) fallback: @JsonProperty("fieldName") on the parameter
					if (hasJsonPropertyName(p, fieldName) && paramHasAnyAnnotationSimpleName(p, simpleNames)) {
						return true;
					}
				}
			}
		} catch (Exception ignored) {
			// best-effort only
		}
		return false;
	}

	/**
	 * Param has any annotation simple name boolean.
	 *
	 * @param p           the p
	 * @param simpleNames the simple names
	 * @return the boolean
	 */
	private static boolean paramHasAnyAnnotationSimpleName(java.lang.reflect.Parameter p, Collection<String> simpleNames) {
		for (Annotation ann : p.getAnnotations()) {
			if (simpleNames.contains(ann.annotationType().getSimpleName())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Has json property name boolean.
	 *
	 * @param p        the p
	 * @param expected the expected
	 * @return the boolean
	 */
	private static boolean hasJsonPropertyName(java.lang.reflect.Parameter p, String expected) {
		try {
			JsonProperty jp = p.getAnnotation(JsonProperty.class);
			return jp != null && expected.equals(jp.value());
		} catch (Exception ignored) {
			return false;
		}
	}

	/**
	 * Find getter method.
	 *
	 * @param f the f
	 * @return the method
	 */
	private static Method findGetter(Field f) {
		String n = f.getName();
		String cap = Character.toUpperCase(n.charAt(0)) + n.substring(1);
		String[] names = (f.getType() == boolean.class || f.getType() == Boolean.class)
				? new String[] { "is" + cap, "get" + cap }
				: new String[] { "get" + cap };
		for (String m : names) {
			try {
				return f.getDeclaringClass().getMethod(m);
			} catch (NoSuchMethodException ignored) {
				// best-effort only
			}
		}
		return null;
	}

	/**
	 * Gets json property.
	 *
	 * @param f the f
	 * @return the json property
	 */
	private static JsonProperty getJsonProperty(Field f) {
		JsonProperty jp = f.getAnnotation(JsonProperty.class);
		if (jp != null) return jp;
		Method g = findGetter(f);
		if (g != null) return g.getAnnotation(JsonProperty.class);
		return null;
	}
}
