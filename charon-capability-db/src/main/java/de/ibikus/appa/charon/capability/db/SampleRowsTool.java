package de.ibikus.appa.charon.capability.db;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** {@code db.sample_rows}. */
final class SampleRowsTool extends DbTool<SampleRowsTool.Input, QueryRunner.Result> {

	private static final int DEFAULT_ROWS = 5;

	record Input(@NotBlank @JsonPropertyDescription(TABLE) String table,
			@Min(1) @Max(20) @JsonPropertyDescription("Number of rows, default 5") Integer rows) {
	}

	SampleRowsTool(Database database) {
		super(database, "db.sample_rows", "Sample rows", "Shows a few rows of a table, personal data masked.", Input.class,
				QueryRunner.Result.class);
	}

	@Override
	public ToolResult<QueryRunner.Result> call(Input input, ToolContext context) {
		int rows = input.rows() == null ? DEFAULT_ROWS : input.rows();
		return database.read((connection, catalog) -> ToolResult.of(QueryRunner.run(connection,
				SqlGuard.selectAll(table(catalog, input.table())), List.of(), rows, context.cancellation())));
	}
}
