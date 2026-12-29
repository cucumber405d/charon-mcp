package de.ibikus.appa.charon.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import de.ibikus.appa.charon.dto.PromptDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PromptService {

    private static final Logger log = LoggerFactory.getLogger(PromptService.class);

    private final PromptLoader promptLoader;
    private final PromptParamResolver paramResolver;
    private final PromptTemplateRenderer templateRenderer;
    private final PromptArgumentsValidator argumentsValidator;
    private final ObjectMapper objectMapper;

    @Autowired
    public PromptService(PromptLoader promptLoader,
                         PromptParamResolver paramResolver,
                         PromptTemplateRenderer templateRenderer,
                         PromptArgumentsValidator argumentsValidator,
                         ObjectMapper objectMapper) {
        this.promptLoader = promptLoader;
        this.paramResolver = paramResolver;
        this.templateRenderer = templateRenderer == null ? new PromptTemplateRenderer() : templateRenderer;
        this.argumentsValidator = argumentsValidator;
        this.objectMapper = objectMapper == null ? new ObjectMapper() : objectMapper;
    }

    // convenience constructor for tests (allows passing mocks)
    public PromptService(PromptLoader promptLoader,
                         PromptParamResolver paramResolver,
                         PromptTemplateRenderer templateRenderer,
                         PromptArgumentsValidator argumentsValidator) {
        this(promptLoader, paramResolver, templateRenderer, argumentsValidator, new ObjectMapper());
    }

    /**
     * Return list of available prompts (name, description, inputSchema as JsonNode)
     */
    public List<PromptDto> listPrompts() {
        List<PromptDto> out = new ArrayList<>();
        for (PromptDefinition def : promptLoader.getAll().values()) {
            JsonNode schemaNode = def.getInputSchema() == null ? null : objectMapper.valueToTree(def.getInputSchema());
            PromptDto dto = new PromptDto(def.getName(), def.getDescription(), schemaNode);
            out.add(dto);
        }
        return out;
    }

    /**
     * Render messages for a prompt by name with given arguments.
     * Returns a Map suitable for MCP: { "messages": [ {role, content}, ... ] }
     */
    public Map<String, Object> getPromptMessages(String name, Map<String, Object> arguments) {
        if (name == null) throw new IllegalArgumentException("prompt name must not be null");

        PromptDefinition def = promptLoader.getByName(name);
        if (def == null) {
            throw new IllegalArgumentException("Unknown prompt: " + name);
        }

        Object version = def.getVersion();
        log.info("Rendering prompt '{}' version={}", name, version == null ? "<none>" : version);

        // validate arguments against JSON schema (using networknt validator)
        Map<String, Object> schema = def.getInputSchema();
        argumentsValidator.validate(schema, arguments == null ? Map.of() : arguments);

        // resolve derived parameters
        Map<String, Object> resolved = paramResolver.resolve(arguments == null ? Map.of() : arguments);

        // render messages
        List<Map<String, Object>> messages = templateRenderer.render(def.getMessagesTemplate(), resolved);

        Map<String, Object> result = new HashMap<>();
        result.put("messages", messages);
        return result;
    }
}
