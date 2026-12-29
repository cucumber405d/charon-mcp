package de.ibikus.mcpserver.controller;

import de.ibikus.mcpserver.dto.InvokeRequestDto;
import de.ibikus.mcpserver.dto.InvokeResponseDto;
import de.ibikus.mcpserver.dto.JsonRpcRequestDto;
import de.ibikus.mcpserver.dto.JsonRpcResponseDto;
import de.ibikus.mcpserver.service.CapabilityService;
import de.ibikus.mcpserver.service.McpUriDomainResolver;
import de.ibikus.mcpserver.service.PromptService;
import de.ibikus.mcpserver.service.ResourceService;
import de.ibikus.mcpserver.service.ResourceTemplateService;
import de.ibikus.mcpserver.service.ToolInvokeService;
import de.ibikus.mcpserver.service.ToolService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/mcp")
public class McpRpcController {

	private static final Logger log = LoggerFactory.getLogger(McpRpcController.class);

	private final ScheduledExecutorService sseScheduler = Executors.newScheduledThreadPool(1);

	private final ToolService toolService;
	private final ToolInvokeService toolInvokeService;
	private final ResourceService resourceService;
	private final ResourceTemplateService resourceTemplateService;
	private final CapabilityService capabilityService;
	private final PromptService promptService;

	private final ObjectMapper objectMapper;

	public McpRpcController(ToolService toolService, ToolInvokeService toolInvokeService,
					ResourceService resourceService, ObjectMapper objectMapper,
					ResourceTemplateService resourceTemplateService, CapabilityService capabilityService,
					PromptService promptService) {
		this.toolService = toolService;
		this.toolInvokeService = toolInvokeService;
		this.resourceService = resourceService;
		this.objectMapper = objectMapper;
		this.resourceTemplateService = resourceTemplateService;
		this.capabilityService = capabilityService;
		this.promptService = promptService;
	}

	@GetMapping(path = "/info", produces = MediaType.APPLICATION_JSON_VALUE)
	public Map<String, Object> mcpInfo(HttpServletRequest request, HttpServletResponse response) {
		log.info("mcpInfo()");
		// Request
		try {
			log.info("\nIN:  HTTP {} {}\nIN:  Accept: {}\nIN:  User-Agent: {}", request.getMethod(),
					request.getRequestURI(), request.getHeader("Accept"), request.getHeader("User-Agent"));
		} catch (Exception ignore) {
		}

		Map<String, Object> result = Map.of("protocol", "mcp", "version", "0.1", "capabilities",
				Map.of("resources", true, "tools", true, "prompts", true));
		// Response
		try {
			ObjectWriter writer = objectMapper.writerWithDefaultPrettyPrinter();
			String prettyJson = writer.writeValueAsString(result);
			String contentType = response.getContentType();
			int status = response.getStatus() == 0 ? 200 : response.getStatus();
			log.info("\nOUT: HTTP {}\nOUT: Content-Type: {}\nOUT: Body:\n{}", status, contentType, prettyJson);
		} catch (Exception ignore) {
		}

		return result;
	}

	@GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter sse(HttpServletResponse res) throws IOException {
		log.info("HIT SSE controller: accept={}", res.getHeader("Accept"));
		res.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
		SseEmitter em = new SseEmitter(0L);
		em.send(SseEmitter.event().name("ready").data("ok"));
		return em;
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.ALL_VALUE)
	public ResponseEntity<JsonRpcResponseDto> rpc(@RequestBody JsonRpcRequestDto req, HttpServletRequest request) {
		log.info("rpc()");
		log.info("MCP RPC HIT controller: method={} uri={} ct={} accept={} ua={}", request.getMethod(),
				request.getRequestURI(), request.getHeader("Content-Type"), request.getHeader("Accept"),
				request.getHeader("User-Agent"));
		String sessionId = request.getHeader("Mcp-Session-Id");
		// Logging incoming HTTP metadata and JSON-RPC request data.
		try {
			String rawBody = null;
			if (request.getContentLength() > 0) {
				rawBody = new String(request.getInputStream().readAllBytes(),
						request.getCharacterEncoding() != null ? request.getCharacterEncoding() : "UTF-8");
			}

			if (sessionId == null || sessionId.isBlank()) {
				sessionId = java.util.UUID.randomUUID().toString();
			}
			String prettyBody = rawBody != null && !rawBody.isBlank()
					? objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(objectMapper.readTree(rawBody))
					: "<empty>";

			log.info(
					"\nIN:  HTTP {} {}\nIN:  Content-Type: {}\nIN:  Accept: {}\nIN:  User-Agent: {}\n MCP-Session-Id: {}\n"
						+ "IN:  JSON-RPC id: {}\nIN:  JSON-RPC method: {}\nIN:  JSON-RPC params: {}\n"
						+ "IN:  Raw JSON body:\n{}",
					request.getMethod(), request.getRequestURI(), request.getHeader("Content-Type"),
					request.getHeader("Accept"), request.getHeader("User-Agent"), sessionId, req.getId(),
					req.getMethod(), req.getParams(), prettyBody);
		} catch (Exception e) {
			log.warn("IN: Logging error", e);
		}
		boolean isNotification = req.getId() == null;
		JsonRpcResponseDto responseDto;
		int httpStatus = 200;
		try {
			responseDto = switch (req.getMethod()) {
			case "ping" -> JsonRpcResponseDto.ok(req.getId(), handlePing());
			case "notifications/initialized" -> {
				log.info("MCP client initialized");
				yield null;
			}
			case "initialize" -> JsonRpcResponseDto.ok(req.getId(), initializeResult());
			case "tools/list" -> JsonRpcResponseDto.ok(req.getId(), Map.of("tools", toolService.getTools()));
			case "tools/call" -> JsonRpcResponseDto.ok(req.getId(),
								handleToolsCall(req.getParams() == null ? Map.of() : req.getParams()));
			case "resources/list" -> {
			    String path = ".";
			    Map<String, Object> p = req.getParams();
			    if (p != null) {
			        Object pathObj = p.get("path");
			        if (pathObj instanceof String s && !s.isBlank()) {
			            path = s;
			        }
			    }
			    yield JsonRpcResponseDto.ok(req.getId(), Map.of("resources", resourceService.listResources(path)));
			}
			case "resources/read" -> JsonRpcResponseDto.ok(req.getId(),
								handleResourcesRead(req.getParams() == null ? Map.of() : req.getParams()));
			case "resources/templates/list" -> JsonRpcResponseDto.ok(req.getId(),
								Map.of("resourceTemplates", resourceTemplateService.listResourceTemplates()));
			case "prompts/list" -> JsonRpcResponseDto.ok(req.getId(), Map.of("prompts", promptService.listPrompts()));
			case "prompts/get" -> {
			    Map<String, Object> p = req.getParams();
			    if (p == null) {
			        throw new IllegalArgumentException("Missing params.name for prompts/get");
			    }
			    String name = (String) p.get("name");
			    if (name == null || name.isBlank()) {
			        throw new IllegalArgumentException("Missing params.name for prompts/get");
			    }
			    Object argumentsObj = p.get("arguments");
			    Map<String, Object> arguments;
			    if (argumentsObj == null) {
			        arguments = null; // allow null arguments
			    } else if (argumentsObj instanceof Map) {
			        @SuppressWarnings("unchecked")
			        Map<String, Object> tmp = (Map<String, Object>) argumentsObj;
			        arguments = tmp;
			    } else {
			        throw new IllegalArgumentException("Missing/invalid params.arguments for prompts/get");
			    }
			    yield JsonRpcResponseDto.ok(req.getId(), promptService.getPromptMessages(name, arguments));
			}
			default -> JsonRpcResponseDto.err(req.getId(), -32601, "Method not found: " + req.getMethod());
			};
		} catch (IllegalArgumentException e) {
			httpStatus = 200;
			responseDto = JsonRpcResponseDto.err(req.getId(), -32000, e.getMessage());
		} catch (Exception e) {
			httpStatus = 200;
			log.error("MCP RPC error", e);
			responseDto = JsonRpcResponseDto.err(req.getId(), -32603, "Internal error: " + e.getMessage());
		}

		// Logging the response.
		try {
			String prettyResponse = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(responseDto);
			log.info("\nOUT: HTTP {}\nOUT: JSON-RPC response:\n{}", httpStatus, prettyResponse);
		} catch (Exception e) {
			log.warn("OUT: Logging error", e);
		}

		if (isNotification) {
			return ResponseEntity.ok().build();
		}

		return ResponseEntity.ok().header("Mcp-Session-Id", sessionId).contentType(MediaType.APPLICATION_JSON)
				.body(responseDto);
	}

	private Map<String, Object> initializeResult() {
		// The minimal response required by an MCP client.
		Map<String, Object> result = new HashMap<>();
		result.put("protocolVersion", "2025-11-25");
		result.put("serverInfo", Map.of("name", "Charon (Appa MCP server)", "version", "0.2"));
		result.put("capabilities", Map.of("tools", Map.of(), "resources", Map.of(), "prompts", Map.of()));
		//result.put("capabilities", capabilityService.getCapabilities());
		return result;
	}

	private Map<String, Object> handlePing() {
		return Map.of();
	} 

	
	@SuppressWarnings("unchecked")
	private Map<String, Object> handleToolsCall(Map<String, Object> params) {
	    String name = (String) params.get("name");
	    Object argumentsObj = params.get("arguments");

	    if (name == null || name.isBlank()) {
	        throw new IllegalArgumentException("Missing params.name for tools/call");
	    }

	    // MCP допускает пустые/null arguments — трактуем как {}
	    Map<String, Object> arguments;
	    if (argumentsObj == null) {
	        arguments = Map.of();
	    } else if (argumentsObj instanceof Map) {
	        arguments = (Map<String, Object>) argumentsObj;
	    } else {
	        throw new IllegalArgumentException("Missing/invalid params.arguments for tools/call");
	    }

	    InvokeRequestDto invokeReq = new InvokeRequestDto();
	    invokeReq.setInput(arguments);

	    InvokeResponseDto invokeRes = toolInvokeService.invoke(name, invokeReq);

	    Object toolResult = invokeRes.getResult();

	    // ✅ ВСЕГДА возвращаем type:"text" для совместимости с Inspector
	    String text;
	    if (toolResult == null) {
	        text = "";
	    } else if (toolResult instanceof Map || toolResult instanceof List) {
	        // сериализуем в валидный JSON (а не Map.toString())
	        text = toJson(toolResult);
	    } else {
	        text = toolResult.toString();
	    }

	    List<Map<String, Object>> content = List.of(
	        Map.of("type", "text", "text", text)
	    );

	    return Map.of("content", content, "isError", false);
	}


	private String toJson(Object value) {
	    try {
	        return objectMapper.writeValueAsString(value);
	    } catch (JsonProcessingException e) {
	        // fallback, чтобы не падать
	        return String.valueOf(value);
	    }
	}


	private Map<String, Object> handleResourcesRead(Map<String, Object> params) {
		String uri = (String) params.get("uri");
		if (uri == null || uri.isBlank()) {
			throw new IllegalArgumentException("Missing params.uri for resources/read");
		}
		var resolved = McpUriDomainResolver.resolve(uri);
		uri = resolved.normalizedUri();

		String text = switch (resolved.domain()) {
		case FS -> resourceService.readAsText(uri);
		case DB -> resourceService.readDbAsText(uri);// TODO make DB Service
		default -> throw new IllegalArgumentException("Unsupported URI domain: " + uri);
		};

		return Map.of("contents", List.of(Map.of("uri", uri, "mimeType", "text/plain", "text", text)));
	}
}
