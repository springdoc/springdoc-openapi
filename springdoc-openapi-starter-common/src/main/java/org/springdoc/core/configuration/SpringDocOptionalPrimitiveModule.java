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

package org.springdoc.core.configuration;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.TypeBindings;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.type.TypeModifier;

/**
 * The type Spring doc optional primitive module. It resolves {@code OptionalInt}, {@code OptionalLong}
 * and {@code OptionalDouble} like the primitive type each of them holds, which is how Jackson
 * writes them: the number itself, or {@code null}. Without it, a property of one of these types
 * leaves the schema of the type that declares it without any content.
 *
 * @author Vadim Lazuk
 */
public class SpringDocOptionalPrimitiveModule extends SimpleModule {

	/**
	 * The primitive type held by each of the optional types that have no type argument.
	 */
	private static final Map<Class<?>, Class<?>> PRIMITIVE_TYPES = Map.of(
			OptionalInt.class, int.class,
			OptionalLong.class, long.class,
			OptionalDouble.class, double.class);

	@Override
	public void setupModule(SetupContext context) {
		context.addTypeModifier(new OptionalPrimitiveTypeModifier());
	}

	/**
	 * The type optional primitive type modifier. It replaces one of the three optional types with the
	 * primitive type it holds, so that swagger-core does not unwrap it to no type at all: it reads the
	 * first contained type of a reference type, and these three have none.
	 */
	private static class OptionalPrimitiveTypeModifier extends TypeModifier {

		@Override
		public JavaType modifyType(JavaType type, Type jdkType, TypeBindings bindings, TypeFactory typeFactory) {
			Class<?> primitiveType = PRIMITIVE_TYPES.get(type.getRawClass());
			if (primitiveType == null)
				return type;
			return typeFactory.constructType(primitiveType);
		}

	}

}
