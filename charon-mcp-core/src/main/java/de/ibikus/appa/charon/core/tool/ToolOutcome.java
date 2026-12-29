package de.ibikus.appa.charon.core.tool;

/** How {@code tools/call} ends: with a result, or with questions the client has to answer first. */
public sealed interface ToolOutcome permits CallToolResult, InputRequired {

	/** For logs and metrics: {@code ok}, {@code error} or {@code asked}. */
	default String label() {
		return switch (this) {
		case CallToolResult result -> result.isError() ? "error" : "ok";
		case InputRequired _ -> "asked";
		};
	}
}
