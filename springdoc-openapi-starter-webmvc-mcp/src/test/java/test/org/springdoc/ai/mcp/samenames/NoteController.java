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
package test.org.springdoc.ai.mcp.samenames;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A controller exposed as MCP tools, without MCP annotations, whose method names are
 * also used by other controllers.
 *
 * @author bnasslahsen
 */
@RestController
@RequestMapping("/api/notes")
public class NoteController {

	/**
	 * Updates a note.
	 * @param id the note id
	 * @return the note id
	 */
	@PutMapping("/{id}")
	public Long update(@PathVariable Long id) {
		return id;
	}

	/**
	 * Deletes a note.
	 * @param id the note id
	 */
	@DeleteMapping("/{id}")
	public void delete(@PathVariable Long id) {
	}

}
