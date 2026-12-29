package de.ibikus.mcpserver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class PromptArgumentsValidator {

    private final ObjectMapper mapper;
    private final JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V201909);

    public PromptArgumentsValidator(ObjectMapper mapper) {
        this.mapper = mapper == null ? new ObjectMapper() : mapper;
    }

    /**
     * Validate arguments against a JSON Schema represented as Map<String,Object>.
     * Throws PromptValidationException with a list of PromptValidationError if validation fails.
     */
    public void validate(Map<String, Object> schemaMap, Map<String, Object> arguments) {
        if (schemaMap == null) return; // nothing to validate against
        JsonNode schemaNode = mapper.valueToTree(schemaMap);
        JsonSchema schema = factory.getSchema(schemaNode);

        JsonNode dataNode = arguments == null ? mapper.createObjectNode() : mapper.valueToTree(arguments);

        Set<ValidationMessage> errors = schema.validate(dataNode);
        if (errors != null && !errors.isEmpty()) {
            List<PromptValidationError> details = errors.stream()
                    .map(vm -> new PromptValidationError(vm.getPath(), vm.getMessage()))
                    .collect(Collectors.toList());
            throw new PromptValidationException(details);
        }
    }
}