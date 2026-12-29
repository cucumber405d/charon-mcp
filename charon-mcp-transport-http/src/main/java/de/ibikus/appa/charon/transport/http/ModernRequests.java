package de.ibikus.appa.charon.transport.http;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;
import de.ibikus.appa.charon.core.rpc.McpDispatcher;
import de.ibikus.appa.charon.core.rpc.ProtocolVersions;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.rpc.RequestMeta;
import de.ibikus.appa.charon.core.session.CancellationSource;
import de.ibikus.appa.charon.core.session.MessageSink;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Streamable HTTP of revision 2026-07-28: every request stands for itself, there are no sessions, and a client cancels a
 * request by closing its connection.
 */
final class ModernRequests {

	private final McpDispatcher dispatcher;
	private final Duration keepAlive;

	ModernRequests(McpDispatcher dispatcher, Duration keepAlive) {
		this.dispatcher = dispatcher;
		this.keepAlive = keepAlive;
	}

	/** Tells requests of this revision from those that belong to a session. */
	static boolean matches(HttpServletRequest request, JsonNode message) {
		if (RequestMeta.isIn(message)) {
			return true;
		}
		// Incomplete requests: the client must get an error it can recognise as one of this revision
		String version = request.getHeader(McpHttpController.VERSION_HEADER);
		return request.getHeader(McpHttpController.SESSION_HEADER) == null
				&& (version != null && ProtocolVersions.MODERN.contains(version)
						|| message.path("method").asString("").equals("server/discover"));
	}

	void handle(JsonNode message, Caller caller, HttpServletRequest request, HttpServletResponse response,
			McpHttpController.ScopeChallenge challenge) throws IOException {
		if (!message.path("method").isString()) {
			McpHttpController.writeJson(response, HttpServletResponse.SC_BAD_REQUEST,
					JsonRpcMessages.error(null, McpException.INVALID_REQUEST, "Invalid Request", Map.of()));
			return;
		}
		if (!message.has("id")) {
			// This revision defines no notifications of the client over HTTP
			response.setStatus(HttpServletResponse.SC_ACCEPTED);
			return;
		}
		RequestMeta meta;
		try {
			meta = RequestMeta.of(message);
			RequestHeaders.check(request, message, meta);
			meta.requireSupportedVersion();
		} catch (McpException e) {
			McpHttpController.writeJson(response, HttpServletResponse.SC_BAD_REQUEST,
					JsonRpcMessages.error(validId(message), e.code(), e.getMessage(), e.data()));
			return;
		}
		CancellationSource cancellation = new CancellationSource();
		PostResponse post = new PostResponse(response, cancellation::cancel);
		boolean streams = McpHttpController.acceptsStream(request);
		RequestContext context = RequestContext.modern(caller, meta, streams ? post : MessageSink.NONE, cancellation);
		CountDownLatch done = new CountDownLatch(1);
		if (streams) {
			Thread.ofVirtual().name("mcp-keep-alive").start(() -> keepAlive(post, done));
		}
		try {
			Optional<ObjectNode> result = dispatcher.dispatch(message, context);
			int status = result.map(ModernRequests::status).orElse(HttpServletResponse.SC_OK);
			if (status == HttpServletResponse.SC_FORBIDDEN) {
				challenge.write(result.get());
			}
			post.finish(result.orElse(null), status);
		} finally {
			done.countDown();
		}
	}

	/**
	 * A request that takes longer than the interval gets an event stream: only writing shows that the client has closed
	 * the connection, and proxies close idle ones.
	 */
	private void keepAlive(PostResponse post, CountDownLatch done) {
		try {
			while (!done.await(keepAlive.toNanos(), TimeUnit.NANOSECONDS)) {
				post.keepAlive();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static int status(ObjectNode response) {
		return switch (response.at("/error/code").asInt(0)) {
		case McpException.METHOD_NOT_FOUND -> HttpServletResponse.SC_NOT_FOUND;
		case McpException.INVALID_REQUEST -> HttpServletResponse.SC_BAD_REQUEST;
		case McpException.INSUFFICIENT_SCOPE -> HttpServletResponse.SC_FORBIDDEN;
		default -> HttpServletResponse.SC_OK;
		};
	}

	private static JsonNode validId(JsonNode message) {
		JsonNode id = message.get("id");
		return id.isString() || id.isIntegralNumber() ? id : null;
	}
}
