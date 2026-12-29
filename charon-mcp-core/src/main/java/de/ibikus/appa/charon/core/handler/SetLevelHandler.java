package de.ibikus.appa.charon.core.handler;

import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.LogLevel;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.rpc.Params;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import tools.jackson.databind.node.ObjectNode;

/** {@code logging/setLevel}: the lowest level of log messages the client wants in this session. */
public final class SetLevelHandler implements McpMethodHandler {

	private static final Map<String, LogLevel> LEVELS = Stream.of(LogLevel.values())
			.collect(Collectors.toMap(level -> level.name().toLowerCase(Locale.ROOT), level -> level));

	@Override
	public String method() {
		return "logging/setLevel";
	}

	@Override
	public Object handle(ObjectNode params, RequestContext context) {
		String name = Params.requiredString(params, "level");
		LogLevel level = LEVELS.get(name);
		if (level == null) {
			throw McpException.invalidParams("Unknown log level: " + name);
		}
		context.session().ifPresent(session -> session.setLogLevel(level));
		return Map.of();
	}
}
