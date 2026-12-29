package de.ibikus.appa.charon.capability.db.catalog;

import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A table or view.
 *
 * @param kind        {@code table}, {@code view}, {@code materialized view} or {@code foreign table}
 * @param description {@code null} if nobody has described it
 * @param synonyms    other names people use for it
 * @param owner       who answers questions about the data
 * @param indexes     definitions of the indexes
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CatalogTable(String schema, String name, String kind, String description, List<String> synonyms,
		String owner, List<CatalogColumn> columns, List<String> primaryKey, List<ForeignKey> foreignKeys,
		List<String> indexes) {

	/** @param references the other table as {@code schema.table} */
	public record ForeignKey(List<String> columns, String references, List<String> referencedColumns) {
	}

	public CatalogTable {
		synonyms = List.copyOf(synonyms);
		columns = List.copyOf(columns);
		primaryKey = List.copyOf(primaryKey);
		foreignKeys = List.copyOf(foreignKeys);
		indexes = List.copyOf(indexes);
	}

	public String qualifiedName() {
		return schema + "." + name;
	}

	public Optional<CatalogColumn> column(String columnName) {
		return columns.stream().filter(column -> column.name().equals(columnName)).findFirst();
	}

	public boolean containsPii() {
		return columns.stream().anyMatch(CatalogColumn::pii);
	}
}
