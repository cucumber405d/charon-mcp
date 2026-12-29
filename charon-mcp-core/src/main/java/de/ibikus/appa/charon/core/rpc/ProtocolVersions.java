package de.ibikus.appa.charon.core.rpc;

import java.util.List;
import java.util.stream.Stream;

/** The revisions of MCP this server speaks, latest first. */
public final class ProtocolVersions {

	/**
	 * With sessions. 2025-06-18 differs from 2025-11-25 only by optional features this server does not use; older
	 * revisions require JSON-RPC batches.
	 */
	public static final List<String> LEGACY = List.of("2025-11-25", "2025-06-18");

	/** Without sessions. */
	public static final List<String> MODERN = List.of("2026-07-28");

	public static final List<String> ALL = Stream.of(MODERN, LEGACY).flatMap(List::stream).toList();

	private ProtocolVersions() {
	}
}
