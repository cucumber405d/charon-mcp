package de.ibikus.appa.charon.capability.db;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code db.execute}: the only tool that changes data; off by default. */
final class ExecuteTool extends DbTool<ExecuteTool.Input, ExecuteTool.Output> {

	static final String WRITE_SCOPE = "db:write";

	/** The statement is short enough for a person to read it as a whole before approving. */
	record Input(
			@NotBlank @Size(max = 4_000) @JsonPropertyDescription("One INSERT, UPDATE or DELETE for PostgreSQL, without comments and RETURNING") String sql,
			@Size(max = 50) @JsonPropertyDescription("Values for the placeholders ? in the statement, in their order") List<String> parameters) {
	}

	record Output(long changedRows) {
	}

	private final DatabaseWriter writer;

	ExecuteTool(Database database, DatabaseWriter writer) {
		super(database, new ToolDescriptor("db.execute", "Change database",
				"Runs one INSERT, UPDATE or DELETE and returns the number of changed rows. A person has to approve it. Check "
						+ "with db.query first which rows it affects. Personal data can be set, but not read or compared.",
				RiskLevel.DESTRUCTIVE).requiring(WRITE_SCOPE), Input.class, Output.class);
		this.writer = writer;
	}

	@Override
	public ToolResult<Output> call(Input input, ToolContext context) {
		String sql = SqlGuard.checkWrite(input.sql(), database.catalog());
		return ToolResult.of(new Output(writer.update(sql, input.parameters() == null ? List.of() : input.parameters(),
				context.cancellation())));
	}
}
