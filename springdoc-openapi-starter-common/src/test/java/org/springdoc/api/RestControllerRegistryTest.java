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

package org.springdoc.api;

import java.util.Collection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Registering the same hidden controller again, as every document build does for the
 * {@code @Hidden} controllers, does not grow the registry.
 *
 * @author bnasslahsen
 */
class RestControllerRegistryTest {

	@AfterEach
	void clean() {
		hiddenRestControllers().remove(HiddenController.class);
	}

	@Test
	void hiddenControllerIsRegisteredOnce() {
		int sizeBefore = hiddenRestControllers().size();
		for (int i = 0; i < 100; i++)
			AbstractOpenApiResource.addHiddenRestControllers(HiddenController.class);

		assertThat(hiddenRestControllers()).hasSize(sizeBefore + 1);
		assertThat(AbstractOpenApiResource.isHiddenRestControllers(HiddenController.class)).isTrue();
	}

	@SuppressWarnings("unchecked")
	private static Collection<Class<?>> hiddenRestControllers() {
		return (Collection<Class<?>>) ReflectionTestUtils.getField(AbstractOpenApiResource.class, "HIDDEN_REST_CONTROLLERS");
	}

	static class HiddenController {
	}

}
