package de.ibikus.appa.charon.capability.db;

import java.util.List;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;

/** {@code db.list_schemas}. */
final class ListSchemasTool extends DbTool<ListSchemasTool.Input, ListSchemasTool.Output> {

	record Input() {
	}

	/** @param tables number of tables and views */
	record Schema(String name, long tables) {
	}

	record Output(List<Schema> schemas) {
	}

	ListSchemasTool(Database database) {
		super(database, "db.list_schemas", "List schemas", "Lists the released schemas of the database.", Input.class,
				Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return database.read((connection, catalog) -> ToolResult.of(new Output(catalog.schemas().stream()
				.map(name -> new Schema(name,
						catalog.tables().stream().filter(table -> table.schema().equals(name)).count()))
				.toList())));
	}
}
