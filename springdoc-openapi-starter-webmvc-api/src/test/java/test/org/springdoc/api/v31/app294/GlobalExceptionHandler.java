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

package test.org.springdoc.api.v31.app294;

import test.org.springdoc.api.v31.app294.HelloController.BookNotFoundException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The type Global exception handler.
 *
 * @author emreekiziltoprak
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(exception = BookNotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public ErrorMessage bookNotFound() {
		return null;
	}

	@ExceptionHandler(produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public ErrorMessage illegalArgumentAsJson(IllegalArgumentException exception) {
		return null;
	}

	@ExceptionHandler(produces = MediaType.TEXT_PLAIN_VALUE)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public String illegalArgumentAsText(IllegalArgumentException exception) {
		return null;
	}

	/**
	 * The type Error message.
	 *
	 * @param message the message
	 */
	public record ErrorMessage(String message) {

	}

}
