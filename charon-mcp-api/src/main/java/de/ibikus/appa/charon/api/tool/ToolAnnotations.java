package de.ibikus.appa.charon.api.tool;

/**
 * Behaviour hints of MCP. Clients use them, for example, to decide when to ask the user; they are not a
 * security boundary.
 *
 * @param readOnlyHint    the tool does not modify its environment
 * @param destructiveHint the tool may overwrite or delete existing data
 * @param idempotentHint  repeating the call with the same arguments has no additional effect
 * @param openWorldHint   the tool talks to an open set of external systems, such as the web
 */
public record ToolAnnotations(boolean readOnlyHint, boolean destructiveHint, boolean idempotentHint,
		boolean openWorldHint) {

	/** Conservative hints for a tool in a closed environment. */
	public static ToolAnnotations of(RiskLevel risk) {
		boolean readOnly = risk == RiskLevel.READ;
		return new ToolAnnotations(readOnly, risk == RiskLevel.DESTRUCTIVE, readOnly, false);
	}
}
