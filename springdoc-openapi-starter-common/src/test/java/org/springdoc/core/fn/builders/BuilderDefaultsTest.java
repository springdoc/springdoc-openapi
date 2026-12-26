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
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import io.swagger.v3.oas.annotations.Operation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springdoc.core.fn.RouterOperation;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that every annotation built by a builder of {@code org.springdoc.core.fn.builders} without calling any
 * setter has the default values of the annotation.
 *
 * @author bnasslahsen
 */
class BuilderDefaultsTest {

	private static final List<String> BUILDERS = List.of("apiresponse", "arrayschema", "content", "discriminatormapping",
			"encoding", "exampleobject", "extension", "extensionproperty", "externaldocumentation", "header", "link",
			"linkparameter", "parameter", "requestbody", "schema", "securityrequirement", "server",
			"servervariable");

	/**
	 * The attributes whose builder value differs from the annotation default, with the same behaviour: an empty
	 * array and the default {@code {""}} both mean no allowable values.
	 */
	private static final List<String> SAME_BEHAVIOUR_AS_DEFAULT = List.of("servervariable.allowableValues");

	static Stream<String> builders() {
		return BUILDERS.stream();
	}

	@ParameterizedTest
	@MethodSource("builders")
	void builtAnnotationHasTheAnnotationDefaults(String builder) throws Exception {
		Class<?> builderClass = Class.forName("org.springdoc.core.fn.builders." + builder + ".Builder");
		Method factory = Arrays.stream(builderClass.getMethods())
				.filter(method -> Modifier.isStatic(method.getModifiers()) && method.getParameterCount() == 0
						&& method.getReturnType() == builderClass)
				.findFirst().orElseThrow();
		Method build = builderClass.getMethod("build");
		Annotation annotation = (Annotation) build.invoke(factory.invoke(null));
		Class<? extends Annotation> annotationType = build.getReturnType().asSubclass(Annotation.class);
		assertThat(annotation.annotationType()).isEqualTo(annotationType);
		assertDefaults(annotationType, annotation, builder);
	}

	@Test
	void builtOperationHasTheAnnotationDefaults() throws Exception {
		RouterOperation routerOperation = org.springdoc.core.fn.builders.operation.Builder.operationBuilder().operationId("op").build();
		Operation operation = routerOperation.getOperation();
		assertThat(operation.annotationType()).isEqualTo(Operation.class);
		assertThat(operation.operationId()).isEqualTo("op");
		for (Method attribute : Operation.class.getDeclaredMethods())
			if (!"operationId".equals(attribute.getName()))
				assertSameValue(attribute.getDefaultValue(), attribute.invoke(operation), "operation." + attribute.getName());
	}

	private static void assertDefaults(Class<? extends Annotation> annotationType, Annotation annotation, String path) throws Exception {
		for (Method attribute : annotationType.getDeclaredMethods()) {
			Object expected = attribute.getDefaultValue();
			Object actual = attribute.invoke(annotation);
			String name = path + "." + attribute.getName();
			if (expected == null)
				// a required attribute left unset is empty
				assertThat(actual).as(name).isIn("", java.lang.reflect.Array.newInstance(attribute.getReturnType().getComponentType() == null ? Object.class : attribute.getReturnType().getComponentType(), 0));
			else if (!SAME_BEHAVIOUR_AS_DEFAULT.contains(name))
				assertSameValue(expected, actual, name);
		}
	}

	private static void assertSameValue(Object expected, Object actual, String name) throws Exception {
		if (expected instanceof Annotation expectedAnnotation) {
			assertThat(actual).as(name).isInstanceOf(expectedAnnotation.annotationType());
			assertDefaultsMatch(expectedAnnotation, (Annotation) actual, name);
		}
		else if (expected instanceof Annotation[] expectedAnnotations) {
			assertThat(((Object[]) actual)).as(name).hasSameSizeAs(expectedAnnotations);
			for (int i = 0; i < expectedAnnotations.length; i++)
				assertDefaultsMatch(expectedAnnotations[i], ((Annotation[]) actual)[i], name + "[" + i + "]");
		}
		else
			assertThat(actual).as(name).isEqualTo(expected);
	}

	private static void assertDefaultsMatch(Annotation expected, Annotation actual, String name) throws Exception {
		for (Method attribute : expected.annotationType().getDeclaredMethods())
			assertSameValue(attribute.invoke(expected), attribute.invoke(actual), name + "." + attribute.getName());
	}

}
