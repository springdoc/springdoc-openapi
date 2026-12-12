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

package test.org.springdoc.api.v31.app288;

import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.v31.AbstractSpringDocTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.test.context.ContextConfiguration;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that every subtype is listed in the oneOf, even when a subtype is also the
 * type of a property of another subtype.
 *
 * @author bnasslahsen
 */
@ContextConfiguration(classes = SpringDocApp288Test.SpringDocTestApp.class)
public class SpringDocApp288Test extends AbstractSpringDocTest {

	private static final String[] ALL_SUBTYPES = { "#/components/schemas/ConstE", "#/components/schemas/EqE",
			"#/components/schemas/MapE" };

	@Test
	void listsEverySubtype() throws Exception {
		String eqe = "$.components.schemas.EqE.allOf[1].properties";
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
				.andExpect(jsonPath("$.components.schemas.Condition.properties.inputProvider.oneOf[*]['$ref']")
						.value(containsInAnyOrder(ALL_SUBTYPES)))
				.andExpect(jsonPath(eqe + ".left.oneOf[*]['$ref']").value(containsInAnyOrder(ALL_SUBTYPES)))
				.andExpect(jsonPath(eqe + ".right.oneOf[*]['$ref']").value(containsInAnyOrder(ALL_SUBTYPES)));
	}

	@SpringBootApplication
	static class SpringDocTestApp {

	}

}
