package test.org.springdoc.api.v31.app289;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The type Hello controller.
 *
 * @author Vadim Lazuk
 */
@RestController
public class HelloController {

	@GetMapping("/stats")
	public Stats stats() {
		return null;
	}

	/**
	 * A query parameter declared with one of the primitive optional types.
	 * @param page the page number, if any
	 * @return the page number
	 */
	@GetMapping("/page")
	public OptionalLong page(@RequestParam(required = false) OptionalInt page) {
		return null;
	}

	/**
	 * A response with a property declared with each of the primitive optional types, and with
	 * {@code Optional} for comparison.
	 *
	 * @param count the count
	 * @param total the total
	 * @param average the average
	 * @param label the label
	 */
	public record Stats(OptionalInt count, OptionalLong total, OptionalDouble average, Optional<String> label) {

	}

}
