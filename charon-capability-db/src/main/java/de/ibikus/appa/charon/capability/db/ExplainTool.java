package de.ibikus.appa.charon.capability.db;

import java.util.List;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code db.explain}. */
final class ExplainTool extends DbTool<ExplainTool.Input, ExplainTool.Output> {

	record Input(@NotBlank @JsonPropertyDescription("One SELECT statement for PostgreSQL, without comments") String sql,
			@Size(max = 50) @JsonPropertyDescription("Values for the placeholders ? in the statement, in their order") List<String> parameters) {
	}

	record Output(String plan) {
	}

	private static final int MAX_LINES = 500;

	ExplainTool(Database database) {
		super(database, "db.explain", "Explain query", "Shows how the database would run a SELECT, without running it.",
				Input.class, Output.class);
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		return database.read((connection, catalog) -> {
			QueryRunner.Result plan = QueryRunner.run(connection, "EXPLAIN " + SqlGuard.check(input.sql(), catalog),
					input.parameters() == null ? List.of() : input.parameters(), MAX_LINES, context.cancellation());
			return ToolResult.of(new Output(
					plan.rows().stream().map(row -> (String) row.getFirst()).collect(Collectors.joining("\n"))));
		});
	}
}
