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

package org.springdoc.core.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a model that is used as the input of the API, for example as a request body.
 * <p>
 * For a Kotlin class, the properties of the primary constructor that have a default value are not
 * listed in the {@code required} array of its schema: a client can leave them out, and the default
 * applies. The same applies to every Kotlin class when
 * {@code springdoc.model-converters.kotlin-default-value-optional-property-customizer.enabled} is
 * {@code true}.
 * <p>
 * The schema of a class is built once, so the schema of an annotated class is also used when the class
 * is returned in a response, where the properties with a default value are always present. Annotate
 * the classes that are used as input only. A property annotated with
 * {@code @Schema(requiredMode = REQUIRED)} stays required.
 *
 * @see <a href="https://github.com/springdoc/springdoc-openapi/issues/3463">#3463</a>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface InputModel {}
