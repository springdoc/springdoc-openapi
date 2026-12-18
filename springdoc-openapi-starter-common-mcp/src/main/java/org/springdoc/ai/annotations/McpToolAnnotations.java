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

package org.springdoc.ai.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares MCP {@link io.modelcontextprotocol.spec.McpSchema.ToolAnnotations} hints for a
 * controller method exposed as an MCP tool.
 *
 * <p>
 * All properties are hints for MCP clients and follow the defaults defined by the MCP
 * specification ({@code readOnlyHint = false}, {@code destructiveHint = true},
 * {@code idempotentHint = false}, {@code openWorldHint = true}). Values set here can be
 * further modified or overridden by user-registered
 * {@link org.springdoc.ai.customizers.McpToolCustomizer} beans via
 * {@link org.springdoc.ai.customizers.McpToolDefinitionContext#setAnnotations}.
 *
 * @author bnasslahsen
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface McpToolAnnotations {

	/**
	 * A human-readable title for the tool. When empty, no title is set on the tool
	 * annotations.
	 * @return the tool title
	 */
	String title() default "";

	/**
	 * If {@code true}, the tool does not modify its environment.
	 * @return {@code true} if the tool is read-only
	 */
	boolean readOnlyHint() default false;

	/**
	 * If {@code true}, the tool may perform destructive updates to its environment. If
	 * {@code false}, the tool performs only additive updates. Meaningful only when
	 * {@link #readOnlyHint()} is {@code false}.
	 * @return {@code true} if the tool may perform destructive updates
	 */
	boolean destructiveHint() default true;

	/**
	 * If {@code true}, calling the tool repeatedly with the same arguments has no
	 * additional effect on its environment. Meaningful only when {@link #readOnlyHint()} is
	 * {@code false}.
	 * @return {@code true} if the tool is idempotent
	 */
	boolean idempotentHint() default false;

	/**
	 * If {@code true}, the tool may interact with an open world of external entities. If
	 * {@code false}, the tool's domain of interaction is closed.
	 * @return {@code true} if the tool interacts with an open world
	 */
	boolean openWorldHint() default true;

}
