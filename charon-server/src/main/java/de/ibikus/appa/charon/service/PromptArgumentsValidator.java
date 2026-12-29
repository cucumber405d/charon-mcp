package de.ibikus.appa.charon.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Validates prompt arguments against the prompt's input JSON Schema. */
@Component
public class PromptArgumentsValidator {

    private final ObjectMapper mapper;

    public PromptArgumentsValidator(ObjectMapper mapper) {
        this.mapper = mapper == null ? JsonMapper.builder().build() : mapper;
    }

    /**
     * Validate arguments against a JSON Schema represented as Map<String,Object>.
     * Throws PromptValidationException with a list of PromptValidationError if validation fails.
     */
    public void validate(Map<String, Object> schemaMap, Map<String, Object> arguments) {
        if (schemaMap == null) return; // nothing to validate against
        JsonNode schemaNode = mapper.valueToTree(schemaMap);
        JsonNode dataNode = arguments == null ? mapper.createObjectNode() : mapper.valueToTree(arguments);
        var errors = JsonSchemas.compile(schemaNode).validate(dataNode);
        if (!errors.isEmpty()) {
            List<PromptValidationError> details = errors.stream()
                    .map(e -> new PromptValidationError(String.valueOf(e.getInstanceLocation()), e.getMessage()))
                    .toList();
            throw new PromptValidationException(details);
        }
    }
}
