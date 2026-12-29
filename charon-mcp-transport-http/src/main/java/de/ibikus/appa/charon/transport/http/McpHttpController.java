package de.ibikus.appa.charon.transport.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.core.handler.InitializeHandler;
import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;
import de.ibikus.appa.charon.core.rpc.McpDispatcher;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.session.McpSession;
import de.ibikus.appa.charon.core.session.MessageSink;
import de.ibikus.appa.charon.core.session.SessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The MCP endpoint {@code /mcp}: Streamable HTTP. A {@code POST} of revision 2026-07-28 goes to {@link ModernRequests};
 * this class serves the revisions with sessions, up to 2025-11-25.
 * <ul>
 * <li>{@code POST} one JSON-RPC message; {@code initialize} creates the session, everything else needs it</li>
 * <li>{@code GET} a stream for messages that belong to no request</li>
 * <li>{@code DELETE} ends the session</li>
 * </ul>
 * The methods block while a request or a stream is open and therefore need virtual threads
 * ({@code spring.threads.virtual.enabled}).
 */
@RestController
@RequestMapping("/mcp")
public class McpHttpController {

	static final String SESSION_HEADER = "Mcp-Session-Id";
	static final String VERSION_HEADER = "MCP-Protocol-Version";

	private static final Logger log = LoggerFactory.getLogger(McpHttpController.class);
	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	/** Tells the client which scopes it lacks. */
	@FunctionalInterface
	interface ScopeChallenge {
		void write(ObjectNode error);
	}

	private final McpDispatcher dispatcher;
	private final ModernRequests modern;
	private final SessionRegistry sessions;
	private final HttpTransportProperties properties;
	private final CallerResolver callers;

	public McpHttpController(McpDispatcher dispatcher, SessionRegistry sessions, HttpTransportProperties properties,
			CallerResolver callers) {
		this.dispatcher = dispatcher;
		this.modern = new ModernRequests(dispatcher, properties.keepAlive());
		this.sessions = sessions;
		this.properties = properties;
		this.callers = callers;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public void post(@RequestBody(required = false) byte[] body, HttpServletRequest request,
			HttpServletResponse response) throws IOException {
		if (rejectOrigin(request, response)) {
			return;
		}
		JsonNode message = parse(body);
		if (message == null) {
			writeJson(response, HttpServletResponse.SC_BAD_REQUEST, JsonRpcMessages.parseError());
			return;
		}
		if (ModernRequests.matches(request, message)) {
			modern.handle(message, callers.resolve(request), request, response, error -> challenge(response, error));
			return;
		}
		if (InitializeHandler.METHOD.equals(message.path("method").asString("")) && message.has("id")) {
			initialize(message, request, response);
			return;
		}
		Optional<McpSession> session = requireSession(request, response);
		if (session.isEmpty()) {
			return;
		}
		// A lost connection does not cancel the request: these revisions want notifications/cancelled
		PostResponse post = new PostResponse(response, () -> {
		});
		boolean streams = message.has("method") && message.has("id") && acceptsStream(request);
		Optional<ObjectNode> result;
		try (var _ = post.keepAlive(streams ? properties.keepAlive() : null)) {
			result = dispatcher.dispatch(message,
					RequestContext.of(callers.resolve(request), session.get(), streams ? post : MessageSink.NONE));
		}
		if (result.isPresent() && isInvalidRequest(result.get())) {
			writeJson(response, HttpServletResponse.SC_BAD_REQUEST, result.get());
		} else if (result.isPresent() && errorCode(result.get()) == McpException.INSUFFICIENT_SCOPE) {
			challenge(response, result.get());
			writeJson(response, HttpServletResponse.SC_FORBIDDEN, result.get());
		} else if (result.isPresent() || message.has("method") && message.has("id")) {
			post.finish(result.orElse(null), HttpServletResponse.SC_OK);
		} else {
			response.setStatus(HttpServletResponse.SC_ACCEPTED);
		}
	}

	@GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public void stream(HttpServletRequest request, HttpServletResponse response) throws IOException {
		if (rejectOrigin(request, response)) {
			return;
		}
		Optional<McpSession> found = requireSession(request, response);
		if (found.isEmpty()) {
			return;
		}
		McpSession session = found.get();
		int number = session.openStream();
		SseStream stream = new SseStream(response);
		try {
			while (session.isOpen(number)) {
				Optional<ObjectNode> message = session.next(number, properties.keepAlive());
				if (message.isPresent()) {
					stream.send(message.get());
				} else if (session.isOpen(number)) {
					stream.keepAlive();
					// An open stream counts as use of the session
					sessions.find(session.id(), principal(request));
				}
			}
		} catch (IOException e) {
			log.debug("The client has closed its stream");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	@DeleteMapping
	public void delete(HttpServletRequest request, HttpServletResponse response) throws IOException {
		if (rejectOrigin(request, response)) {
			return;
		}
		Optional<McpSession> session = requireSession(request, response);
		if (session.isPresent()) {
			sessions.remove(session.get());
			response.setStatus(HttpServletResponse.SC_NO_CONTENT);
		}
	}

	private void initialize(JsonNode message, HttpServletRequest request, HttpServletResponse response)
			throws IOException {
		Caller caller = callers.resolve(request);
		ObjectNode result = dispatcher.dispatch(message, RequestContext.of(caller, null, MessageSink.NONE)).orElseThrow();
		if (isInvalidRequest(result)) {
			writeJson(response, HttpServletResponse.SC_BAD_REQUEST, result);
			return;
		}
		if (result.has("result")) {
			McpSession session = sessions.create(result.at("/result/protocolVersion").asString(),
					caller.principal().orElse(null),
					message.at("/params/capabilities") instanceof ObjectNode declared ? declared : MAPPER.createObjectNode());
			response.setHeader(SESSION_HEADER, session.id());
		}
		writeJson(response, HttpServletResponse.SC_OK, result);
	}

	/**
	 * Protects a local server from DNS rebinding: there the browser regards the request as same-origin, so that
	 * CORS does not stop it, but the {@code Origin} header still names the foreign page.
	 */
	private boolean rejectOrigin(HttpServletRequest request, HttpServletResponse response) throws IOException {
		String origin = request.getHeader(HttpHeaders.ORIGIN);
		if (origin == null || properties.allowedOrigins().contains(origin)) {
			return false;
		}
		log.warn("Rejected a request with an origin that is not in mcp.http.allowed-origins");
		reject(response, HttpServletResponse.SC_FORBIDDEN, "Origin not allowed");
		return true;
	}

	/** Finds the session and checks the revision; writes the error response if one of them is wrong. */
	private Optional<McpSession> requireSession(HttpServletRequest request, HttpServletResponse response)
			throws IOException {
		String id = request.getHeader(SESSION_HEADER);
		if (id == null || id.isBlank()) {
			reject(response, HttpServletResponse.SC_BAD_REQUEST, "Missing header " + SESSION_HEADER);
			return Optional.empty();
		}
		Optional<McpSession> session = sessions.find(id, principal(request));
		if (session.isEmpty()) {
			reject(response, HttpServletResponse.SC_NOT_FOUND, "Session not found");
			return session;
		}
		String version = request.getHeader(VERSION_HEADER);
		if (version != null && !version.equals(session.get().protocolVersion())) {
			reject(response, HttpServletResponse.SC_BAD_REQUEST,
					VERSION_HEADER + " must be " + session.get().protocolVersion());
			return Optional.empty();
		}
		return session;
	}

	private Principal principal(HttpServletRequest request) {
		return callers.resolve(request).principal().orElse(null);
	}

	private void challenge(HttpServletResponse response, ObjectNode error) {
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, callers.challenge(
				error.at("/error/data/requiredScopes").valueStream().map(JsonNode::asString).toList()));
	}

	static boolean acceptsStream(HttpServletRequest request) {
		return Collections.list(request.getHeaders(HttpHeaders.ACCEPT)).stream()
				.anyMatch(accept -> accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE));
	}

	private static JsonNode parse(byte[] body) {
		if (body == null || body.length == 0) {
			return null;
		}
		try {
			return MAPPER.readTree(body);
		} catch (JacksonException e) {
			log.debug("MCP parse error: {}", e.getClass().getSimpleName());
			return null;
		}
	}

	private static boolean isInvalidRequest(ObjectNode response) {
		return errorCode(response) == McpException.INVALID_REQUEST;
	}

	private static int errorCode(ObjectNode response) {
		return response.at("/error/code").asInt(0);
	}

	private static void reject(HttpServletResponse response, int status, String message) throws IOException {
		writeJson(response, status, JsonRpcMessages.error(null, McpException.INVALID_REQUEST, message, Map.of()));
	}

	static void writeJson(HttpServletResponse response, int status, ObjectNode body) throws IOException {
		byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
		response.setStatus(status);
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setContentLength(bytes.length);
		response.getOutputStream().write(bytes);
	}
}
