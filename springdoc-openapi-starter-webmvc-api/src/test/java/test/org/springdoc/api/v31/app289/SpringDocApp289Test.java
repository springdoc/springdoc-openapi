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

package test.org.springdoc.api.v31.app289;

import org.junit.jupiter.api.Nested;
import test.org.springdoc.api.v30.AbstractSpringDocV30NestedTest;
import test.org.springdoc.api.v31.AbstractSpringDocV31Test;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A property or a parameter declared as {@code OptionalInt}, {@code OptionalLong} or
 * {@code OptionalDouble} is documented like the primitive type it holds, and not as nothing: the
 * schema of the type that declares such a property is not dropped.
 *
 * @see <a href="https://github.com/springdoc/springdoc-openapi/issues/3486">#3486</a>
 *
 * @author Vadim Lazuk
 */
public class SpringDocApp289Test extends AbstractSpringDocV31Test {

	@SpringBootApplication
	static class SpringDocTestApp {

	}

	@Nested
	class OpenApi30 extends AbstractSpringDocV30NestedTest {
	}

}
