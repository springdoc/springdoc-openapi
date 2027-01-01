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

package test.org.springdoc.api.v31.app298;

import java.util.List;

import test.org.springdoc.api.v31.app298.orders.Order;
import test.org.springdoc.api.v31.app298.tickets.Ticket;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations using types with the same simple name in different packages.
 *
 * @author ppuetsch
 */
@RestController
public class HelloController {

	@GetMapping("/orders")
	public List<Order> findOrders(@RequestParam test.org.springdoc.api.v31.app298.orders.Status status) {
		return List.of();
	}

	@GetMapping("/tickets")
	public List<Ticket> findTickets(@RequestParam test.org.springdoc.api.v31.app298.tickets.Status status) {
		return List.of();
	}

}
