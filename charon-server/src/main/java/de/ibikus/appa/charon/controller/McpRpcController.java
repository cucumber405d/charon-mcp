package de.ibikus.appa.charon.controller;

import java.io.IOException;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;
import de.ibikus.appa.charon.core.rpc.McpDispatcher;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * HTTP endpoint for MCP at {@code /mcp}. It only translates between HTTP and the {@link McpDispatcher}; protocol
 * methods and error codes are handled there.
 */
@RestController
@RequestMapping("/mcp")
public class McpRpcController {

	private static final Logger log = LoggerFactory.getLogger(McpRpcController.class);

	private final McpDispatcher dispatcher;

	public McpRpcController(McpDispatcher dispatcher) {
		this.dispatcher = dispatcher;
	}

	@GetMapping(path = "/info", produces = MediaType.APPLICATION_JSON_VALUE)
	public Map<String, Object> mcpInfo() {
		return Map.of("protocol", "mcp", "version", "0.1", "capabilities",
				Map.of("resources", true, "tools", true, "prompts", true));
	}

	@GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter sse(HttpServletResponse res) throws IOException {
		res.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
		SseEmitter em = new SseEmitter(0L);
		em.send(SseEmitter.event().name("ready").data("ok"));
		return em;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.ALL_VALUE)
	public ResponseEntity<JsonNode> rpc(@RequestBody JsonNode message,
			@RequestHeader(name = "Mcp-Session-Id", required = false) String requestedSession, Principal principal) {
		String sessionId = requestedSession == null || requestedSession.isBlank() ? UUID.randomUUID().toString()
				: requestedSession;
		return dispatcher.dispatch(message, RequestContext.of(principal))
				.map(response -> ResponseEntity.ok().header("Mcp-Session-Id", sessionId)
						.contentType(MediaType.APPLICATION_JSON).<JsonNode>body(response))
				.orElseGet(() -> ResponseEntity.accepted().build());
	}

	/** Malformed JSON body → JSON-RPC parse error. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<JsonNode> parseError(HttpMessageNotReadableException e) {
		log.debug("MCP parse error: {}", e.getMostSpecificCause().getClass().getSimpleName());
		return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(JsonRpcMessages.parseError());
	}
}
