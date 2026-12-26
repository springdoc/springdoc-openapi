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

package org.springdoc.core.fn.builders;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.ReflectionUtils;

/**
 * Builds the annotations of the builders of this package: each attribute of the annotation takes the value of the
 * builder field with the same name, or its default value when the builder has no such field or the field is
 * {@code null}. A required attribute (without default value) left {@code null} is empty.
 *
 * @author bnasslahsen
 */
public final class BuilderAnnotations {

	/**
	 * Instantiates a new Builder annotations.
	 */
	private BuilderAnnotations() {
	}

	/**
	 * Synthesizes an annotation from the fields of a builder.
	 *
	 * @param <A>            the annotation type
	 * @param builder        the builder
	 * @param annotationType the annotation type
	 * @return the annotation
	 */
	public static <A extends Annotation> A synthesize(Object builder, Class<A> annotationType) {
		return synthesize(builder, annotationType, Map.of());
	}

	/**
	 * Synthesizes an annotation from the fields of a builder.
	 *
	 * @param <A>            the annotation type
	 * @param builder        the builder
	 * @param annotationType the annotation type
	 * @param overrides      the attribute values that do not come from a builder field with the same name
	 * @return the annotation
	 */
	public static <A extends Annotation> A synthesize(Object builder, Class<A> annotationType, Map<String, Object> overrides) {
		Map<String, Object> attributes = new LinkedHashMap<>();
		for (Method attribute : annotationType.getDeclaredMethods()) {
			Field field = ReflectionUtils.findField(builder.getClass(), attribute.getName());
			if (field != null) {
				ReflectionUtils.makeAccessible(field);
				Object value = ReflectionUtils.getField(field, builder);
				if (value != null)
					attributes.put(attribute.getName(), value);
			}
			if (!attributes.containsKey(attribute.getName()) && attribute.getDefaultValue() == null)
				attributes.put(attribute.getName(), emptyValue(attribute.getReturnType()));
		}
		attributes.putAll(overrides);
		return AnnotationUtils.synthesizeAnnotation(attributes, annotationType, null);
	}

	/**
	 * Gets the empty value of a required attribute.
	 *
	 * @param type the attribute type
	 * @return an empty string or an empty array
	 */
	private static Object emptyValue(Class<?> type) {
		if (type.isArray())
			return Array.newInstance(type.getComponentType(), 0);
		if (type == String.class)
			return "";
		throw new IllegalStateException("No empty value for an attribute of type " + type.getName());
	}

}
