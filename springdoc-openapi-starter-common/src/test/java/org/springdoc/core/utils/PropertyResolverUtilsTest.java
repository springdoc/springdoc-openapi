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

package org.springdoc.core.utils;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;

import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.StaticMessageSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the resolution of message keys and placeholders in the documentation texts.
 *
 * @author bnasslahsen
 */
class PropertyResolverUtilsTest {

	private final StaticMessageSource messageSource = new StaticMessageSource();

	private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

	private final SpringDocConfigProperties properties = new SpringDocConfigProperties();

	private final PropertyResolverUtils resolver = new PropertyResolverUtils(beanFactory, messageSource, properties);

	@Test
	void messageKeyIsTranslated() {
		messageSource.addMessage("greeting", Locale.FRENCH, "Bonjour");

		assertThat(resolver.resolve("greeting", Locale.FRENCH)).isEqualTo("Bonjour");
	}

	@Test
	void textThatIsNotAMessageKeyIsKept() {
		assertThat(resolver.resolve("Returns the pet", Locale.FRENCH)).isEqualTo("Returns the pet");
	}

	@Test
	void codeAsDefaultMessageIsKept() {
		messageSource.setUseCodeAsDefaultMessage(true);

		assertThat(resolver.resolve("Returns the pet", Locale.FRENCH)).isEqualTo("Returns the pet");
	}

	@Test
	void placeholderIsResolvedWhenTheTextIsNotAMessageKey() {
		beanFactory.addEmbeddedValueResolver(value -> value.replace("${app.name}", "petstore"));

		assertThat(resolver.resolve("${app.name}", Locale.FRENCH)).isEqualTo("petstore");
	}

	@Test
	void messagesAreNotLookedUpWhenI18nIsDisabled() {
		messageSource.addMessage("greeting", Locale.FRENCH, "Bonjour");
		properties.setDisableI18n(true);

		assertThat(resolver.resolve("greeting", Locale.FRENCH)).isEqualTo("greeting");
	}

}
