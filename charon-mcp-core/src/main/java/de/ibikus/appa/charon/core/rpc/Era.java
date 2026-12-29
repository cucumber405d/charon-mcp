package de.ibikus.appa.charon.core.rpc;

/** The two families of protocol revisions, named as in the MCP specification. The server speaks both. */
public enum Era {

	/** Up to 2025-11-25: a session that begins with {@code initialize}. */
	LEGACY,

	/** From 2026-07-28: every request carries what the server must know, see {@link RequestMeta}. */
	MODERN
}
