package de.ibikus.appa.charon.capability.db.catalog;

import java.util.List;
import java.util.Optional;

/**
 * The tables clients may read. A table that is not in here does not exist for them.
 *
 * @param schemas the released schemas in the order in which a name without a schema is looked up
 */
public record Catalog(List<String> schemas, List<CatalogTable> tables) {

	public Catalog {
		schemas = List.copyOf(schemas);
		tables = List.copyOf(tables);
	}

	public Catalog withTables(List<CatalogTable> newTables) {
		return new Catalog(schemas, newTables);
	}

	/** @param schema {@code null} to look the table up in all schemas */
	public Optional<CatalogTable> find(String schema, String name) {
		return schemas.stream().filter(candidate -> schema == null || candidate.equals(schema))
				.flatMap(candidate -> tables.stream()
						.filter(table -> table.schema().equals(candidate) && table.name().equals(name)))
				.findFirst();
	}

	/** @param name {@code table} or {@code schema.table} */
	public Optional<CatalogTable> find(String name) {
		int dot = name.indexOf('.');
		return dot < 0 ? find(null, name) : find(name.substring(0, dot), name.substring(dot + 1));
	}
}
