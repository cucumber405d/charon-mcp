package de.ibikus.mcpserver.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import de.ibikus.mcpserver.dto.CapabilityDto;
import de.ibikus.mcpserver.dto.InvokeRequestDto;
import de.ibikus.mcpserver.dto.InvokeResponseDto;
import de.ibikus.mcpserver.dto.ResourceDto;
import de.ibikus.mcpserver.dto.SchemaDto;
import de.ibikus.mcpserver.dto.ToolDto;
import de.ibikus.mcpserver.service.CapabilityService;
import de.ibikus.mcpserver.service.ResourceService;
import de.ibikus.mcpserver.service.SchemaService;
import de.ibikus.mcpserver.service.ToolInvokeService;
import de.ibikus.mcpserver.service.ToolService;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

//@RestController
//@RequestMapping("/api/mcp")
public class McpController {

	private static final Logger logger = LoggerFactory.getLogger(McpController.class);

	private final ToolService toolService;
	private final ToolInvokeService toolInvokeService;
	private final ResourceService resourceService;
	private final SchemaService schemaService;
	private final CapabilityService capabilityService;
	private final ObservationRegistry observationRegistry;

	public McpController(ToolService toolService, ResourceService resourceService, SchemaService schemaService,
			CapabilityService capabilityService, ToolInvokeService toolInvokeService,
			ObservationRegistry observationRegistry) {
		this.toolService = toolService;
		this.resourceService = resourceService;
		this.schemaService = schemaService;
		this.capabilityService = capabilityService;
		this.toolInvokeService = toolInvokeService;
		this.observationRegistry = observationRegistry;
	}
	
	@GetMapping
	public Map<String, Object> mcpRoot() {
		logger.info("mcpRoot()");
	    return Map.of(
	        "protocol", "mcp",
	        "version", "0.1",
	        "capabilities", Map.of(
	            "tools", true,
	            "resources", true
	        )
	    );
	}

	// http://localhost:8080/mcp/ping
	@GetMapping("/ping")
	public Map<String, Object> ping() {
		logger.debug("DEBUG ping message");
		logger.info("INFO ping message");
		Map<String, Object> response = new HashMap<>();
		response.put("ping-pong", true);
		return response;
	}

	// http://localhost:8080/mcp/health
	@GetMapping("/health")
	public Map<String, Object> health() {
		logger.info("health()");
		Map<String, Object> response = new HashMap<>();
		response.put("status", "UP");
		response.put("timestamp", Instant.now().toString());
		return response;
	}

	// http://localhost:8080/mcp/info
	@GetMapping("/info")
	public Map<String, Object> info() {
		logger.info("info()");
		Map<String, Object> response = new HashMap<>();
		response.put("serverName", "MCP Server");
		response.put("version", "1.0.0");
		response.put("build", "2024-06-01T12:00:00Z");
		response.put("javaVersion", System.getProperty("java.version"));
		response.put("springBootVersion", org.springframework.boot.SpringBootVersion.getVersion());
		return response;
	}

	// http://localhost:8080/mcp/capabilities
	@GetMapping("/capabilities")
	public CapabilityDto capabilities() {
		logger.info("capabilities()");
		return capabilityService.getCapabilities();
	}

	// http://localhost:8080/mcp/tools
	@GetMapping("/tools")
	public List<ToolDto> tools() {
		logger.info("tools()");
		return toolService.getTools();
	}

	// http://localhost:8080/mcp/resources
	@GetMapping("/resources")
	public List<ResourceDto> resources() {
		logger.info("resources()");
		return resourceService.listResources(".");
	}

	// http://localhost:8080/mcp/schemas
	@GetMapping("/schemas")
	public List<SchemaDto> schemas() {
		logger.info("schemas()");
		return schemaService.getSchemas();
	}

	// http://localhost:8080/mcp/tools/{toolName}/invoke
	// curl -X POST http://localhost:8080/mcp/tools/fs.read/invoke -H "Content-Type:
	// application/json" -d '{"input":{"path":"/test.txt"}}'
	/*
	 * OK: curl -X POST http://localhost:8080/mcp/tools/fs.read/invoke \ -H
	 * "Content-Type: application/json" \ -d '{"input":{}}' NOK: curl -X POST
	 * http://localhost:8080/mcp/tools/unknown/invoke \ -H
	 * "Content-Type: application/json" \ -d '{"input":{}}'
	 * 
	 */
	@PostMapping("/tools/{toolName}/invoke")
	public InvokeResponseDto invokeTool(@PathVariable String toolName, @RequestBody InvokeRequestDto request) {
		logger.info("invokeTool()");
		return Observation.createNotStarted("mcp.invoke", observationRegistry).lowCardinalityKeyValue("tool", toolName)
				.observe(() -> {

					logger.info("Invoke start tool={} input={}", toolName, request.getInput());

					InvokeResponseDto response = toolInvokeService.invoke(toolName, request);

					logger.info("Invoke success tool={} status={}", toolName, response.getStatus());

					return response;
				});
	}

}
