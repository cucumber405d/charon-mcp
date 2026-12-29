package de.ibikus.mcpserver.controller;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.ibikus.mcpserver.dto.InvokeRequestDto;
import de.ibikus.mcpserver.dto.InvokeResponseDto;
import de.ibikus.mcpserver.dto.JsonRpcRequestDto;
import de.ibikus.mcpserver.dto.JsonRpcResponseDto;
import de.ibikus.mcpserver.error.ClientSafeException;
import de.ibikus.mcpserver.service.McpUriDomainResolver;
import de.ibikus.mcpserver.service.PromptService;
import de.ibikus.mcpserver.service.PromptValidationException;
import de.ibikus.mcpserver.service.ResourceService;
import de.ibikus.mcpserver.service.ResourceTemplateService;
import de.ibikus.mcpserver.service.ToolInvokeService;
import de.ibikus.mcpserver.service.ToolService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * MCP endpoint: JSON-RPC 2.0 over HTTP POST at {@code /mcp}.
 * <p>
 * Error handling follows the MCP specification:
 * <ul>
 * <li>malformed JSON → {@code -32700}, a request without method → {@code -32600},
 * unknown method → {@code -32601}, invalid parameters (unknown tool, missing name) → {@code -32602};</li>
 * <li>a failing tool → a normal result with {@code isError: true}, so the model can read the reason and react.
 * Only messages of {@link ClientSafeException}s reach the client; everything else is logged and reported as a
 * generic failure.</li>
 * </ul>
 * Request and response bodies are not logged: they may contain file contents and other user data.
 */
@RestController
@RequestMapping("/mcp")
public class McpRpcController {

	private static final Logger log = LoggerFactory.getLogger(McpRpcController.class);

	static final int PARSE_ERROR = -32700;
	static final int INVALID_REQUEST = -32600;
	static final int METHOD_NOT_FOUND = -32601;
	static final int INVALID_PARAMS = -32602;
	static final int INTERNAL_ERROR = -32603;

	private final ToolService toolService;
	private final ToolInvokeService toolInvokeService;
	private final ResourceService resourceService;
	private final ResourceTemplateService resourceTemplateService;
	private final PromptService promptService;
	private final ObjectMapper objectMapper;

	public McpRpcController(ToolService toolService, ToolInvokeService toolInvokeService,
			ResourceService resourceService, ObjectMapper objectMapper,
			ResourceTemplateService resourceTemplateService, PromptService promptService) {
		this.toolService = toolService;
		this.toolInvokeService = toolInvokeService;
		this.resourceService = resourceService;
		this.objectMapper = objectMapper;
		this.resourceTemplateService = resourceTemplateService;
		this.promptService = promptService;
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
	public ResponseEntity<JsonRpcResponseDto> rpc(@RequestBody JsonRpcRequestDto req, HttpServletRequest request) {
		String sessionId = request.getHeader("Mcp-Session-Id");
		if (sessionId == null || sessionId.isBlank()) {
			sessionId = UUID.randomUUID().toString();
		}
		log.debug("MCP request method={} id={} session={}", req.getMethod(), req.getId(), sessionId);

		if (req.getMethod() == null || req.getMethod().isBlank()
				|| (req.getJsonrpc() != null && !"2.0".equals(req.getJsonrpc()))) {
			return json(sessionId, JsonRpcResponseDto.err(req.getId(), INVALID_REQUEST, "Invalid Request"));
		}

		boolean isNotification = req.getId() == null;
		Map<String, Object> params = req.getParams() == null ? Map.of() : req.getParams();
		JsonRpcResponseDto responseDto;
		try {
			responseDto = switch (req.getMethod()) {
			case "ping" -> JsonRpcResponseDto.ok(req.getId(), Map.of());
			case "notifications/initialized" -> {
				log.info("MCP client initialized, session={}", sessionId);
				yield null;
			}
			case "initialize" -> JsonRpcResponseDto.ok(req.getId(), initializeResult());
			case "tools/list" -> JsonRpcResponseDto.ok(req.getId(), Map.of("tools", toolService.getTools()));
			case "tools/call" -> JsonRpcResponseDto.ok(req.getId(), handleToolsCall(params));
			case "resources/list" -> {
				String path = params.get("path") instanceof String s && !s.isBlank() ? s : ".";
				yield JsonRpcResponseDto.ok(req.getId(), Map.of("resources", resourceService.listResources(path)));
			}
			case "resources/read" -> JsonRpcResponseDto.ok(req.getId(), handleResourcesRead(params));
			case "resources/templates/list" -> JsonRpcResponseDto.ok(req.getId(),
					Map.of("resourceTemplates", resourceTemplateService.listResourceTemplates()));
			case "prompts/list" -> JsonRpcResponseDto.ok(req.getId(), Map.of("prompts", promptService.listPrompts()));
			case "prompts/get" -> JsonRpcResponseDto.ok(req.getId(), handlePromptsGet(params));
			default -> JsonRpcResponseDto.err(req.getId(), METHOD_NOT_FOUND, "Method not found: " + req.getMethod());
			};
		} catch (IllegalArgumentException | PromptValidationException e) {
			responseDto = JsonRpcResponseDto.err(req.getId(), INVALID_PARAMS, e.getMessage());
		} catch (RuntimeException e) {
			if (e instanceof ClientSafeException) {
				responseDto = JsonRpcResponseDto.err(req.getId(), INVALID_PARAMS, e.getMessage());
			} else {
				log.error("MCP request failed: method={} id={}", req.getMethod(), req.getId(), e);
				responseDto = JsonRpcResponseDto.err(req.getId(), INTERNAL_ERROR, "Internal error");
			}
		}

		if (isNotification) {
			return ResponseEntity.accepted().build();
		}
		log.debug("MCP response method={} id={} error={}", req.getMethod(), req.getId(),
				responseDto.getError() == null ? "-" : responseDto.getError().getCode());
		return json(sessionId, responseDto);
	}

	/** Malformed JSON body → JSON-RPC parse error with {@code id: null}. */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<Map<String, Object>> parseError(HttpMessageNotReadableException e) {
		log.debug("MCP parse error: {}", e.getMostSpecificCause().getClass().getSimpleName());
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("jsonrpc", "2.0");
		body.put("id", null);
		body.put("error", Map.of("code", PARSE_ERROR, "message", "Parse error"));
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body(body);
	}

	private ResponseEntity<JsonRpcResponseDto> json(String sessionId, JsonRpcResponseDto body) {
		return ResponseEntity.ok().header("Mcp-Session-Id", sessionId).contentType(MediaType.APPLICATION_JSON)
				.body(body);
	}

	private Map<String, Object> initializeResult() {
		Map<String, Object> result = new HashMap<>();
		result.put("protocolVersion", "2025-11-25");
		result.put("serverInfo", Map.of("name", "Charon (Appa MCP server)", "version", "0.2"));
		result.put("capabilities", Map.of("tools", Map.of(), "resources", Map.of(), "prompts", Map.of()));
		return result;
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> handleToolsCall(Map<String, Object> params) {
		String name = params.get("name") instanceof String s ? s : null;
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("Missing params.name for tools/call");
		}
		Object argumentsObj = params.get("arguments");
		Map<String, Object> arguments;
		if (argumentsObj == null) {
			arguments = Map.of(); // MCP allows missing arguments
		} else if (argumentsObj instanceof Map) {
			arguments = (Map<String, Object>) argumentsObj;
		} else {
			throw new IllegalArgumentException("Invalid params.arguments for tools/call: must be an object");
		}

		// Unknown or denied tool: a protocol error (-32602), not a tool error
		toolService.getAllowedToolOrThrow(name);

		InvokeRequestDto invokeReq = new InvokeRequestDto();
		invokeReq.setInput(arguments);
		Object toolResult;
		try {
			InvokeResponseDto invokeRes = toolInvokeService.invoke(name, invokeReq);
			toolResult = invokeRes.getResult();
		} catch (RuntimeException e) {
			if (e instanceof ClientSafeException) {
				log.debug("Tool '{}' failed: {}", name, e.getMessage());
				return toolResult(e.getMessage(), true);
			}
			log.error("Tool '{}' failed with an internal error", name, e);
			return toolResult("Tool '" + name + "' failed with an internal error", true);
		}

		String text;
		if (toolResult == null) {
			text = "";
		} else if (toolResult instanceof Map || toolResult instanceof List) {
			text = toJson(toolResult);
		} else {
			text = toolResult.toString();
		}
		return toolResult(text, false);
	}

	private static Map<String, Object> toolResult(String text, boolean isError) {
		return Map.of("content", List.of(Map.of("type", "text", "text", text)), "isError", isError);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> handlePromptsGet(Map<String, Object> params) {
		String name = params.get("name") instanceof String s ? s : null;
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("Missing params.name for prompts/get");
		}
		Object argumentsObj = params.get("arguments");
		Map<String, Object> arguments;
		if (argumentsObj == null) {
			arguments = null;
		} else if (argumentsObj instanceof Map) {
			arguments = (Map<String, Object>) argumentsObj;
		} else {
			throw new IllegalArgumentException("Invalid params.arguments for prompts/get: must be an object");
		}
		return promptService.getPromptMessages(name, arguments);
	}

	private String toJson(Object value) {
		try {
			return objectMapper.writeValueAsString(value);
		} catch (JsonProcessingException e) {
			return String.valueOf(value);
		}
	}

	private Map<String, Object> handleResourcesRead(Map<String, Object> params) {
		String uri = params.get("uri") instanceof String s ? s : null;
		if (uri == null || uri.isBlank()) {
			throw new IllegalArgumentException("Missing params.uri for resources/read");
		}
		var resolved = McpUriDomainResolver.resolve(uri);
		uri = resolved.normalizedUri();
		String text = switch (resolved.domain()) {
		case FS -> resourceService.readAsText(uri);
		case DB -> resourceService.readDbAsText(uri); // DB capability follows in stage 4
		default -> throw new IllegalArgumentException("Unsupported URI domain: " + uri);
		};
		return Map.of("contents", List.of(Map.of("uri", uri, "mimeType", "text/plain", "text", text)));
	}
}
