package de.ibikus.appa.charon.capability.db;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code db.query}. */
final class QueryTool extends DbTool<QueryTool.Input, QueryRunner.Result> {

	record Input(
			@NotBlank @JsonPropertyDescription("One SELECT statement for PostgreSQL, without comments") String sql,
			@Size(max = 50) @JsonPropertyDescription("Values for the placeholders ? in the statement, in their order") List<String> parameters,
			@Min(1) @JsonPropertyDescription("Maximum number of rows") Integer maxRows) {
	}

	private final int limit;

	QueryTool(Database database, int limit) {
		super(database, "db.query", "Query database",
				"Runs one SELECT and returns the rows. Pass values as parameters. Personal data is masked: it cannot be "
						+ "read, compared or joined. Look at db.describe_table first.",
				Input.class, QueryRunner.Result.class);
		this.limit = limit;
	}

	@Override
	public ToolResult<QueryRunner.Result> call(Input input, ToolContext context) {
		int rows = input.maxRows() == null ? limit : Math.min(input.maxRows(), limit);
		return database.read((connection, catalog) -> ToolResult.of(QueryRunner.run(connection,
				SqlGuard.check(input.sql(), catalog), input.parameters() == null ? List.of() : input.parameters(), rows,
				context.cancellation())));
	}
}
