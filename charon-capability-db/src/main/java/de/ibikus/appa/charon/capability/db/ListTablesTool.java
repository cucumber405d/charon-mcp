package de.ibikus.appa.charon.capability.db;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.capability.db.catalog.CatalogTable;

/** {@code db.list_tables}. */
final class ListTablesTool extends DbTool<ListTablesTool.Input, ListTablesTool.Output> {

	record Input(@JsonPropertyDescription("Name of a schema. Default: all released schemas") String schema) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Table(String name, String kind, String description) {

		static Table of(CatalogTable table) {
			return new Table(table.qualifiedName(), table.kind(), table.description());
		}
	}

	record Output(List<Table> tables) {
	}

	ListTablesTool(Database database) {
		super(database, "db.list_tables", "List tables", "Lists tables and views with their meaning.", Input.class,
				Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return database.read((connection, catalog) -> {
			if (input.schema() != null && !catalog.schemas().contains(input.schema())) {
				throw new DbException("Unknown schema: " + input.schema());
			}
			return ToolResult.of(new Output(catalog.tables().stream()
					.filter(table -> input.schema() == null || table.schema().equals(input.schema()))
					.map(Table::of).toList()));
		});
	}
}
