package de.ibikus.appa.charon.capability.db.catalog;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A table or view.
 *
 * @param kind          {@code table}, {@code view}, {@code materialized view} or {@code foreign table}
 * @param description   {@code null} if nobody has described it
 * @param synonyms      other names people use for it
 * @param owner         who answers questions about the data
 * @param indexes       definitions of the indexes
 * @param estimatedRows {@code null} if unknown
 * @param joins         how to combine it with other tables
 * @param samples       a few rows by column name, personal data masked
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record CatalogTable(String schema, String name, String kind, String description, List<String> synonyms,
		String owner, List<CatalogColumn> columns, List<String> primaryKey, List<ForeignKey> foreignKeys,
		List<String> indexes, Long estimatedRows, List<Join> joins, List<Map<String, Object>> samples) {

	/**
	 * A reference to another table, from the database or declared in a YAML file.
	 *
	 * @param references the other table as {@code schema.table}
	 */
	public record ForeignKey(List<String> columns, String references, List<String> referencedColumns) {

		public ForeignKey {
			columns = List.copyOf(columns);
			referencedColumns = List.copyOf(referencedColumns);
		}
	}

	/**
	 * @param table     the other table as {@code schema.table}
	 * @param condition for {@code JOIN … ON}, with the names of the tables as qualifiers
	 */
	public record Join(String table, String condition) {
	}

	public CatalogTable {
		synonyms = List.copyOf(synonyms);
		columns = List.copyOf(columns);
		primaryKey = List.copyOf(primaryKey);
		foreignKeys = List.copyOf(foreignKeys);
		indexes = List.copyOf(indexes);
		joins = List.copyOf(joins);
		samples = List.copyOf(samples);
	}

	/** A table of which only the structure is known. */
	public CatalogTable(String schema, String name, String kind, String description, List<CatalogColumn> columns,
			List<String> primaryKey, List<ForeignKey> foreignKeys, List<String> indexes) {
		this(schema, name, kind, description, List.of(), null, columns, primaryKey, foreignKeys, indexes, null, List.of(),
				List.of());
	}

	public CatalogTable withMeaning(String newDescription, List<String> newSynonyms, String newOwner) {
		return new CatalogTable(schema, name, kind, newDescription, newSynonyms, newOwner, columns, primaryKey, foreignKeys,
				indexes, estimatedRows, joins, samples);
	}

	public CatalogTable withColumns(List<CatalogColumn> newColumns) {
		return new CatalogTable(schema, name, kind, description, synonyms, owner, newColumns, primaryKey, foreignKeys,
				indexes, estimatedRows, joins, samples);
	}

	public CatalogTable withForeignKeys(List<ForeignKey> newForeignKeys) {
		return new CatalogTable(schema, name, kind, description, synonyms, owner, columns, primaryKey, newForeignKeys,
				indexes, estimatedRows, joins, samples);
	}

	public CatalogTable withEstimatedRows(Long newEstimatedRows) {
		return new CatalogTable(schema, name, kind, description, synonyms, owner, columns, primaryKey, foreignKeys, indexes,
				newEstimatedRows, joins, samples);
	}

	public CatalogTable withJoins(List<Join> newJoins) {
		return new CatalogTable(schema, name, kind, description, synonyms, owner, columns, primaryKey, foreignKeys, indexes,
				estimatedRows, newJoins, samples);
	}

	public CatalogTable withSamples(List<Map<String, Object>> newSamples) {
		return new CatalogTable(schema, name, kind, description, synonyms, owner, columns, primaryKey, foreignKeys, indexes,
				estimatedRows, joins, newSamples);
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
