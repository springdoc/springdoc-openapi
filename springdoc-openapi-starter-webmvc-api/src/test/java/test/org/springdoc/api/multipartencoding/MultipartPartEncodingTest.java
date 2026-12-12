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

package test.org.springdoc.api.multipartencoding;

import java.nio.charset.StandardCharsets;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.Constants;
import test.org.springdoc.api.AbstractCommonTest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Documents the individual content types of multiple parts in one multipart request.
 *
 * @author 6londe
 */
@SpringBootTest
@ContextConfiguration(classes = MultipartPartEncodingTest.TestApplication.class)
class MultipartPartEncodingTest extends AbstractCommonTest {

	private static final String CSV = "text/csv";
	private static final String VENDOR_JSON = "application/vnd.example+json";
	private static final String MULTIPART = ".post.requestBody.content['multipart/form-data']";

	@Test
	void keepsEachPartsContentType() throws Exception {
		String mediaType = "$.paths['/typed-upload']" + MULTIPART;
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
				.andExpect(jsonPath(mediaType + ".schema.properties.file").exists())
				.andExpect(jsonPath(mediaType + ".schema.properties.metadata").exists())
				.andExpect(jsonPath(mediaType + ".encoding.file.contentType").value(CSV))
				.andExpect(jsonPath(mediaType + ".encoding.metadata.contentType").value(MediaType.APPLICATION_JSON_VALUE));
		mockMvc.perform(multipart("/typed-upload")
				.file(new MockMultipartFile("file", "data.csv", CSV, "name\nAda\n".getBytes(StandardCharsets.UTF_8)))
				.file(new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE,
						"{\"name\":\"Ada\"}".getBytes(StandardCharsets.UTF_8))))
				.andExpect(status().isOk()).andExpect(content().string("Ada"));
	}

	@Test
	void preservesExplicitRequestBodyEncoding() throws Exception {
		String mediaType = "$.paths['/explicit-upload']" + MULTIPART;
		mockMvc.perform(get(Constants.DEFAULT_API_DOCS_URL)).andExpect(status().isOk())
				.andExpect(jsonPath(mediaType + ".encoding.metadata.contentType").value(VENDOR_JSON))
				.andExpect(jsonPath(mediaType + ".encoding.file.contentType").value(CSV));
	}

	@SpringBootApplication
	@Import(UploadController.class)
	static class TestApplication {
	}

	@RestController
	static class UploadController {

		@PostMapping(path = "/typed-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
		public String upload(
				@RequestPart("file") @Parameter(content = @Content(mediaType = CSV,
						schema = @Schema(type = "string", format = "binary"))) MultipartFile file,
				@RequestPart("metadata") @Parameter(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = Metadata.class))) Metadata metadata) {
			return metadata.name();
		}

		@PostMapping(path = "/explicit-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
		@RequestBody(content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
				encoding = @Encoding(name = "metadata", contentType = VENDOR_JSON)))
		public String explicitUpload(
				@RequestPart("metadata") @Parameter(content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = Metadata.class))) Metadata metadata,
				@RequestPart("file") @Parameter(content = @Content(mediaType = CSV,
						schema = @Schema(type = "string", format = "binary"))) MultipartFile file) {
			return metadata.name();
		}
	}

	record Metadata(String name) {
	}
}
