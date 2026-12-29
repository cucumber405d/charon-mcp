package de.ibikus.mcpserver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.ibikus.mcpserver.dto.InvokeRequestDto;
import de.ibikus.mcpserver.dto.InvokeResponseDto;
import de.ibikus.mcpserver.tools.FileTool;
import org.springframework.stereotype.Service;

/**
 * Executes MCP tools by name:
 * - checks tool existence and policy (via ToolService)
 * - validates the arguments against the tool's input schema (via ToolArgumentsValidator)
 * - converts input map to typed DTO (via ObjectMapper)
 * - calls tool.execute(typedInput)
 * - returns InvokeResponseDto
 */
@Service
public class ToolInvokeService {

    private final ToolService toolService;
    private final ToolArgumentsValidator argumentsValidator;
    private final ObjectMapper objectMapper;

    public ToolInvokeService(ToolService toolService, ToolArgumentsValidator argumentsValidator,
            ObjectMapper objectMapper) {
        this.toolService = toolService;
        this.argumentsValidator = argumentsValidator;
        this.objectMapper = objectMapper;
    }

    public InvokeResponseDto invoke(String toolName, InvokeRequestDto request) {

        FileTool<?> tool = toolService.getAllowedToolOrThrow(toolName);

        argumentsValidator.validate(toolName, request.getInput());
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
