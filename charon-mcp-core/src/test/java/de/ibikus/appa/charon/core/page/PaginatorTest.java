package de.ibikus.appa.charon.core.page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import de.ibikus.appa.charon.api.error.McpException;

class PaginatorTest {

	private final Paginator paginator = new Paginator(2);

	@Test
	void walksThroughAllItemsInSortedOrder() {
		List<String> items = List.of("e", "a", "d", "b", "c");
		List<String> seen = new ArrayList<>();
		String cursor = null;
		int pages = 0;
		do {
			Paginator.Page<String> page = paginator.page(items, Function.identity(), cursor);
			seen.addAll(page.items());
			cursor = page.nextCursor();
			pages++;
		} while (cursor != null);

		assertThat(seen).containsExactly("a", "b", "c", "d", "e");
		assertThat(pages).isEqualTo(3);
	}

	@Test
	void exactlyFullPageHasNoNextCursor() {
		assertThat(paginator.page(List.of("a", "b"), Function.identity(), null).nextCursor()).isNull();
	}

	@Test
	void removedItemsDoNotShiftTheNextPage() {
		String cursor = paginator.page(List.of("a", "b", "c", "d"), Function.identity(), null).nextCursor();

		assertThat(paginator.page(List.of("c", "d"), Function.identity(), cursor).items()).containsExactly("c", "d");
	}

	@ParameterizedTest
	@ValueSource(strings = { "???", "YWJj", "" })
	void unknownCursorIsAnInvalidParamsError(String cursor) {
		assertThatThrownBy(() -> paginator.page(List.of("a"), Function.identity(), cursor))
				.isInstanceOfSatisfying(McpException.class, e -> assertThat(e.code()).isEqualTo(-32602));
	}

	@Test
	void pageSizeMustBePositive() {
		assertThatThrownBy(() -> new Paginator(0)).isInstanceOf(IllegalArgumentException.class);
	}
}
