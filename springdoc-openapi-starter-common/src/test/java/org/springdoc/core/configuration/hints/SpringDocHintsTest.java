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

package org.springdoc.core.configuration.hints;

import io.swagger.v3.core.converter.ModelConverters;
import org.junit.jupiter.api.Test;

import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the native hints registered by {@link SpringDocHints}.
 *
 * @author bnasslahsen
 */
class SpringDocHintsTest {

	@Test
	void swaggerModelConvertersIsRegistered() {
		RuntimeHints hints = new RuntimeHints();
		new SpringDocHints().registerHints(hints, getClass().getClassLoader());

		assertThat(RuntimeHintsPredicates.reflection().onType(ModelConverters.class).withMemberCategory(MemberCategory.INVOKE_DECLARED_METHODS)).accepts(hints);
	}

}
