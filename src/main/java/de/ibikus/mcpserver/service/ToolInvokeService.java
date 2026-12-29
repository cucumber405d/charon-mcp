package de.ibikus.mcpserver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.ibikus.mcpserver.dto.InvokeRequestDto;
import de.ibikus.mcpserver.dto.InvokeResponseDto;
import de.ibikus.mcpserver.tools.FileTool;
import org.springframework.stereotype.Service;

/**
 * Executes MCP tools by name:
 * - checks tool existence and policy (via ToolService)
 * - converts input map to typed DTO (via ObjectMapper)
 * - calls tool.execute(typedInput)
 * - returns InvokeResponseDto
 */
@Service
public class ToolInvokeService {

    private final ToolService toolService;
    private final ObjectMapper objectMapper;

    public ToolInvokeService(ToolService toolService, ObjectMapper objectMapper) {
        this.toolService = toolService;
        this.objectMapper = objectMapper;
    }

    public InvokeResponseDto invoke(String toolName, InvokeRequestDto request) {

        FileTool<?> tool = toolService.getAllowedToolOrThrow(toolName);

        Object typedInput = objectMapper.convertValue(request.getInput(), tool.getInputType());
        Object result = executeUnsafe(tool, typedInput);

        InvokeResponseDto response = new InvokeResponseDto();
        response.setTool(toolName);
        response.setStatus("OK");
        response.setResult(result);
        return response;
    }

    @SuppressWarnings("unchecked")
    private Object executeUnsafe(FileTool<?> tool, Object typedInput) {
        return ((FileTool<Object>) tool).execute(typedInput);
    }
}
