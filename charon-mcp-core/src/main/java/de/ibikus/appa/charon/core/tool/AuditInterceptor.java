package de.ibikus.appa.charon.core.tool;

import java.security.Principal;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.api.error.McpException;

/**
 * Writes one line per tool call to the logger {@code charon.audit}: who called what, with which outcome. The
 * arguments are left out, because they may contain file contents and other user data.
 */
public final class AuditInterceptor implements ToolInterceptor {

	private static final Logger log = LoggerFactory.getLogger("charon.audit");

	@Override
	public CallToolResult intercept(ToolCall call, Chain chain) {
		long start = System.nanoTime();
		String outcome = "failed";
		try {
			CallToolResult result = chain.proceed(call);
			outcome = result.isError() ? "error" : "ok";
			return result;
		} catch (McpException e) {
			outcome = "denied";
			throw e;
		} finally {
			log.info("tool={} risk={} caller={} outcome={} ms={}", call.tool().name(), call.tool().risk(),
					call.context().principal().map(Principal::getName).orElse("-"), outcome,
					Duration.ofNanos(System.nanoTime() - start).toMillis());
		}
	}
}
