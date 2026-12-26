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

package test.org.springdoc.api.v31.app280;

import org.junit.jupiter.api.Nested;
import org.springdoc.core.customizers.JavaNullablePropertyCustomizer;
import test.org.springdoc.api.v30.AbstractSpringDocV30NestedTest;
import test.org.springdoc.api.v31.AbstractSpringDocV31Test;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The {@link JavaNullablePropertyCustomizer} is opt-in, so by default {@code @Nullable} properties
 * are not marked nullable.
 *
 * @author Mattias-Sehlstedt
 */
public class SpringDocApp280Test extends AbstractSpringDocV31Test {

	@SpringBootApplication
	static class SpringDocTestApp {
	}

	@Nested
	class OpenApi30 extends AbstractSpringDocV30NestedTest {
	}

}
