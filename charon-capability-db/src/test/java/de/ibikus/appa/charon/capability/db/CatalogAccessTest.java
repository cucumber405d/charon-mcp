package de.ibikus.appa.charon.capability.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.capability.db.catalog.Catalog;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable.Join;

/** Resources, prompts and completion without a database. */
class CatalogAccessTest {

	private final Database database = mock(Database.class);
	private final DbResourceProvider resources = new DbResourceProvider(database);
	private final DbPrompts prompts = new DbPrompts(database);
	private final DbCompletion completion = new DbCompletion(database);

	private static CatalogTable table(String schema, String name) {
		return new CatalogTable(schema, name, "table", null, List.of(), List.of(), List.of(), List.of());
	}

	@BeforeEach
	void setUp() {
		when(database.catalog()).thenReturn(new Catalog(List.of("shop", "Lager 1"),
				List.of(table("shop", "customer"), table("shop", "orders"), table("Lager 1", "a/b"))));
	}

	@Test
	void unusualNamesSurviveTheUri() {
		assertThat(resources.list()).extracting(ResourceDescriptor::uri).containsExactly("db://shop", "db://Lager%201",
				"db://shop/customer", "db://shop/orders", "db://Lager%201/a%2Fb");
		assertThat(resources.read("db://Lager%201/a%2Fb").getFirst().toString()).contains("## Lager 1.a/b");
	}

	@Test
	void unknownResourcesAreNotFound() {
		for (String uri : List.of("db://", "db://secret", "db://shop/none", "db://shop/", "db://shop/orders/id")) {
			assertThatThrownBy(() -> resources.read(uri)).as(uri).isInstanceOfSatisfying(McpException.class,
					e -> assertThat(e.code()).isEqualTo(McpException.RESOURCE_NOT_FOUND));
		}
		assertThatThrownBy(() -> resources.read("db://%zz")).hasMessageContaining("Malformed");
	}

	@Test
	void withoutTheDatabaseOnlyItsResourcesAreMissing() {
		when(database.catalog()).thenThrow(new DbException("down"));
		assertThat(resources.list()).isEmpty();
		assertThat(completion.complete(request(new CompletionRequest.Prompt("db.explain_table"), "table", ""))).isEmpty();
		assertThatThrownBy(() -> resources.read("db://shop")).isInstanceOf(McpException.class).hasMessage("down");
		assertThatThrownBy(() -> prompts.get("db.explain_table", Map.of("table", "orders"), Caller.UNRESTRICTED))
				.isInstanceOf(McpException.class);
	}

	@Test
	void promptsNeedTheScopeAndTheirArguments() {
		Caller stranger = mock(Caller.class);
		when(stranger.hasScope(anyString())).thenReturn(false);
		assertThatThrownBy(() -> prompts.get("db.text_to_sql", Map.of("question", "x"), stranger))
				.isInstanceOfSatisfying(McpException.class,
						e -> assertThat(e.code()).isEqualTo(McpException.INSUFFICIENT_SCOPE));
		assertThatThrownBy(() -> prompts.get("db.text_to_sql", Map.of(), Caller.UNRESTRICTED))
				.hasMessageContaining("question");
		assertThatThrownBy(() -> prompts.get("db.explain_table", Map.of("table", "none"), Caller.UNRESTRICTED))
				.hasMessageContaining("Unknown table");
		assertThat(prompts.get("other", Map.of(), Caller.UNRESTRICTED)).isEmpty();
	}

	@Test
	void aLargeDatabaseIsReducedToTheTablesOfTheQuestion() {
		CatalogTable orders = table("shop", "orders").withJoins(List.of(new Join("shop.customer", "x")));
		List<CatalogTable> many = Stream.concat(Stream.of(table("shop", "customer"), orders),
				IntStream.range(0, 50).mapToObj(i -> table("shop", "other_" + i))).toList();
		Catalog catalog = new Catalog(List.of("shop"), many);

		assertThat(DbPrompts.relevant(catalog, "How many orders?")).extracting(CatalogTable::name)
				.containsExactly("orders", "customer");
		assertThat(DbPrompts.relevant(catalog, "weather")).hasSize(52);
	}

	@Test
	void completesSchemasAndTables() {
		var template = new CompletionRequest.ResourceTemplate("db://{schema}/{table}");
		assertThat(completion.complete(request(template, "schema", "S"))).containsExactly("shop");
		assertThat(completion.complete(new CompletionRequest(template, "table", "", Map.of("schema", "shop"))))
				.containsExactly("customer", "orders");
		assertThat(completion.complete(request(new CompletionRequest.Prompt("db.explain_table"), "table", "shop.o")))
				.containsExactly("shop.orders");
		assertThat(completion.complete(request(new CompletionRequest.Prompt("fs.first_lines"), "path", ""))).isEmpty();
	}

	private static CompletionRequest request(CompletionRequest.Reference reference, String argument, String value) {
		return new CompletionRequest(reference, argument, value, Map.of());
	}
}
