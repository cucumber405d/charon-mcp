package de.ibikus.mcpserver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.ibikus.mcpserver.dto.PromptDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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

    // keep minimal validator as deprecated fallback (not used by default)
    @Deprecated
    private List<String> validateArguments(Map<String, Object> arguments, Map<String, Object> schema) {
        List<String> errors = new ArrayList<>();
        if (schema == null) return errors;

        // required
        Object requiredObj = schema.get("required");
        if (requiredObj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> reqList = (List<Object>) requiredObj;
            for (Object o : reqList) {
                String key = Objects.toString(o, null);
                if (key == null || key.isEmpty()) continue;
                if (arguments == null || !arguments.containsKey(key) || arguments.get(key) == null) {
                    errors.add("missing required property: " + key);
                }
            }
        }

        // properties/type checks
        Object propsObj = schema.get("properties");
        if (propsObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> props = (Map<String, Object>) propsObj;
            if (props != null && !props.isEmpty() && arguments != null && !arguments.isEmpty()) {
                for (Map.Entry<String, Object> e : props.entrySet()) {
                    String propName = e.getKey();
                    Object propSchema = e.getValue();
                    if (!(propSchema instanceof Map)) continue;
                    @SuppressWarnings("unchecked")
                    Map<String, Object> propSchemaMap = (Map<String, Object>) propSchema;
                    Object typeObj = propSchemaMap.get("type");
                    if (typeObj == null) continue;
                    String expected = Objects.toString(typeObj, "");
                    if (!arguments.containsKey(propName)) continue; // non-required missing allowed
                    Object val = arguments.get(propName);
                    if (val == null) continue; // null allowed unless required
                    if (!typeMatches(val, expected)) {
                        errors.add("property '" + propName + "' expected type " + expected + " but was " + val.getClass().getSimpleName());
                    }
                }
            }
        }

        return errors;
    }

    private boolean typeMatches(Object val, String expected) {
        String ex = expected == null ? "" : expected.toLowerCase();
        switch (ex) {
            case "string":
                return val instanceof CharSequence;
            case "number":
                return val instanceof Number;
            case "integer":
                return (val instanceof Integer) || (val instanceof Long) || (val instanceof Short) || (val instanceof Byte);
            case "boolean":
                return val instanceof Boolean;
            case "object":
                return val instanceof Map;
            case "array":
                return val instanceof List || val.getClass().isArray();
            default:
                // unknown type -> accept
                return true;
        }
    }
}