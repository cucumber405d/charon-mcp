package de.ibikus.appa.charon.capability.db.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BusinessStepTest {

	private static final Pattern NAMES = Pattern.compile(".*mail.*");

	@TempDir
	Path directory;

	private final Catalog structure = new Catalog(List.of("shop"),
			List.of(new CatalogTable("shop", "customer", "table", "from the database", List.of(), null,
					List.of(column("id"), column("email"), column("mail_count"), column("nickname")), List.of("id"), List.of(),
					List.of())));

	private static CatalogColumn column(String name) {
		return new CatalogColumn(name, "text", true, null, List.of(), null, List.of(), false);
	}

	private CatalogTable enrich(String yaml) throws Exception {
		Files.writeString(directory.resolve("shop.yaml"), yaml);
		return new BusinessStep(directory, NAMES).enrich(structure, null).find("customer").orElseThrow();
	}

	private static List<String> pii(CatalogTable table) {
		return table.columns().stream().filter(CatalogColumn::pii).map(CatalogColumn::name).toList();
	}

	@Test
	void filesAddMeaningAndDecideAboutPersonalData() throws Exception {
		CatalogTable customer = enrich("""
				schema: shop
				tables:
				  customer:
				    synonyms: [client]
				    owner: sales
				    columns:
				      nickname: {pii: true, description: Name in the forum}
				      mail_count: {pii: false, unit: letters}
				""");
		assertThat(customer.description()).isEqualTo("from the database");
		assertThat(customer.synonyms()).containsExactly("client");
		assertThat(customer.column("mail_count").orElseThrow().unit()).isEqualTo("letters");
		assertThat(pii(customer)).containsExactly("email", "nickname");
	}

	@Test
	void withoutFilesTheNamesDecide() {
		Catalog catalog = new BusinessStep(null, NAMES).enrich(structure, null);
		assertThat(pii(catalog.tables().getFirst())).containsExactly("email", "mail_count");
	}

	@Test
	void mistakesAreNotForgiven() {
		for (String yaml : List.of("schema: shop\ntables: {customer: {columns: {nickname: {pi: true}}}}", "tables: {}",
				"schema: shop", "- a", "schema: shop\ntables: {customer: {columns: {nick: {pii: true}}}}")) {
			assertThatThrownBy(() -> enrich(yaml)).as(yaml).isInstanceOf(InvalidCatalogException.class);
		}
	}

	@Test
	void unknownTablesAndColumnsWithoutPersonalDataAreTolerated() throws Exception {
		assertThat(enrich("schema: shop\ntables: {other: {}, customer: {columns: {old: {description: gone}}}}").columns())
				.hasSize(4);
	}
}
