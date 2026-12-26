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

package org.springdoc.core.providers;

import java.util.Currency;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests {@link WebConversionServiceProvider#getSpringConvertedType(Class)}.
 *
 * @author bnasslahsen
 */
class WebConversionServiceProviderTest {

	@Test
	void convertedTypeIsTheSourceTypeOfTheRegisteredConverter() {
		WebConversionServiceProvider provider = newProvider();
		assertEquals(String.class, provider.getSpringConvertedType(Currency.class));
		assertEquals(String.class, provider.getSpringConvertedType(UUID.class));
	}

	@Test
	void typeWithoutConverterIsReturnedUnchanged() {
		WebConversionServiceProvider provider = newProvider();
		assertEquals(Foo.class, provider.getSpringConvertedType(Foo.class));
	}

	@Test
	void convertersAddedAfterTheFirstLookupAreFound() {
		WebConversionServiceProvider provider = newProvider();
		assertEquals(Foo.class, provider.getSpringConvertedType(Foo.class));
		((GenericConversionService) ReflectionTestUtils.getField(provider, "formattingConversionService"))
				.addConverter(Long.class, Foo.class, (Converter<Long, Foo>) source -> new Foo());
		assertEquals(Long.class, provider.getSpringConvertedType(Foo.class));
	}

	private static WebConversionServiceProvider newProvider() {
		WebConversionServiceProvider provider = new WebConversionServiceProvider();
		provider.setApplicationContext(new GenericApplicationContext());
		provider.afterPropertiesSet();
		return provider;
	}

	static class Foo {
	}

}
