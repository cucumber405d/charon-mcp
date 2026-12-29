
package de.ibikus.appa.charon.service;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import de.ibikus.appa.charon.dto.ToolDto;
import de.ibikus.appa.charon.tools.FileTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class ToolService {

	private static final Logger logger = LoggerFactory.getLogger(ToolService.class);

	private final Map<String, FileTool<?>> toolRegistry;
	private final ToolPolicyService toolPolicyService;
	private final ToolSchemaService toolSchemaService;

	@Autowired
	public ToolService(List<FileTool<?>> fileTools, ToolPolicyService toolPolicyService, ToolSchemaService toolSchemaService) {
		this.toolPolicyService = toolPolicyService;
		this.toolSchemaService = toolSchemaService;
		Map<String, FileTool<?>> map = new LinkedHashMap<>();
		for (FileTool<?> tool : fileTools) {
		    String name = tool.getName();
		    if (map.containsKey(name)) {
		        throw new IllegalStateException("Duplicate tool name detected: " + name);
		    }
		    map.put(name, tool);
		}
		this.toolRegistry = Collections.unmodifiableMap(map);
		logger.info("Registered tools: {}", toolRegistry.keySet());
		logger.info("Allowed tools: {}", getAllowedToolNames().stream().sorted().toList());

	}

	private Set<String> getAllowedToolNames() {
		return toolRegistry.keySet().stream().filter(toolPolicyService::isAllowed).collect(Collectors.toSet());
	}

	public List<ToolDto> getTools() {
		return toolRegistry.values().stream().filter(tool -> toolPolicyService.isAllowed(tool.getName())).map(tool -> {
			ToolDto dto = new ToolDto();
			dto.setName(tool.getName());
			dto.setDescription(tool.getDescription());
			dto.setReadOnly(tool.isReadOnly());
			dto.setInputSchema(toolSchemaService.getInputSchemaOrThrow(tool.getName()));
			return dto;
		}).collect(Collectors.toList());
	}

	public FileTool<?> getAllowedToolOrThrow(String name) {
	    FileTool<?> tool = toolRegistry.get(name);
	    if (tool == null) {
	        throw new IllegalArgumentException("Unknown tool: " + name);
	    }
	    if (!toolPolicyService.isAllowed(name)) {
	        throw new IllegalArgumentException("Tool '" + name + "' is denied by policy.");
	    }
	    return tool;
	}

}
