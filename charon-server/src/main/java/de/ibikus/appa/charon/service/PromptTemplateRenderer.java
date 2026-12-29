package de.ibikus.appa.charon.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders message templates by substituting placeholders in the form {{var}} with values from a params map.
 */
@Component
public class PromptTemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*(.+?)\\s*\\}\\}");

    private final boolean strict;

    public PromptTemplateRenderer() {
        this(false);
    }

    public PromptTemplateRenderer(boolean strict) {
        this.strict = strict;
    }

    /**
     * Render templates into MCP message objects: Map with keys "role" and "content".
     */
    public List<Map<String, Object>> render(List<MessageTemplate> templates, Map<String, Object> params) {
        Objects.requireNonNull(templates, "templates must not be null");
        if (params == null) params = Map.of();

        // convert params to String map for toString conversion
        Map<String, String> strMap = new HashMap<>();
        for (Map.Entry<String, Object> e : params.entrySet()) {
            strMap.put(e.getKey(), e.getValue() == null ? "" : Objects.toString(e.getValue()));
        }

        List<Map<String, Object>> out = new ArrayList<>(templates.size());

        for (MessageTemplate t : templates) {
            String role = t == null ? null : t.getRole();
            String content = t == null ? "" : t.getContent();
            if (content == null) content = "";

            String rendered = renderContent(content, strMap);

            Map<String, Object> m = new HashMap<>();
            m.put("role", role);
            m.put("content", rendered);
            out.add(m);
        }

        return out;
    }

    private String renderContent(String content, Map<String, String> strMap) {
        Matcher matcher = PLACEHOLDER.matcher(content);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            if (strMap.containsKey(key)) {
                String replacement = strMap.get(key);
                // escape backslashes and dollars for replacement
                replacement = Matcher.quoteReplacement(replacement);
                matcher.appendReplacement(sb, replacement);
            } else {
                if (strict) {
                    throw new IllegalArgumentException("Missing template parameter: " + key);
                } else {
                    matcher.appendReplacement(sb, "");
                }
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}