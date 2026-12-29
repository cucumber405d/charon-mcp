package de.ibikus.appa.charon.capability.db;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;
import jakarta.validation.constraints.NotBlank;

/** {@code db.describe_table}. */
final class DescribeTableTool extends DbTool<DescribeTableTool.Input, CatalogTable> {

	record Input(@NotBlank @JsonPropertyDescription(TABLE) String table) {
	}

	DescribeTableTool(Database database) {
		super(database, "db.describe_table", "Describe table",
				"Explains a table: columns with type, meaning and unit, keys, foreign keys and indexes. Columns with pii "
						+ "contain personal data; queries see only masked values of them.",
				Input.class, CatalogTable.class);
	}

	@Override
	public ToolResult<CatalogTable> call(Input input, ToolContext context) {
		return database.read((connection, catalog) -> ToolResult.of(table(catalog, input.table())));
	}
}
