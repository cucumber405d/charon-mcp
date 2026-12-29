package de.ibikus.appa.charon.prompt;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.prompt.PromptMessage;

/**
 * Renders message templates: placeholders <code>{{name}}</code> are replaced with the values, unknown ones with an
 * empty string (or an error in strict mode).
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

	public List<PromptMessage> render(List<MessageTemplate> templates, Map<String, Object> values) {
		return templates.stream()
				.map(template -> new PromptMessage(role(template.getRole()), Content.text(text(template, values))))
				.toList();
	}

	/** MCP has no system role: instructions of a prompt are sent as a user message. */
	private static PromptMessage.Role role(String role) {
		return "assistant".equals(role) ? PromptMessage.Role.ASSISTANT : PromptMessage.Role.USER;
	}

	private String text(MessageTemplate template, Map<String, Object> values) {
		if (template.getContent() == null) {
			return "";
		}
		return PLACEHOLDER.matcher(template.getContent()).replaceAll(match -> {
			Object value = values.get(match.group(1));
			if (value == null && strict && !values.containsKey(match.group(1))) {
				throw new IllegalArgumentException("Missing template parameter: " + match.group(1));
			}
			return Matcher.quoteReplacement(value == null ? "" : value.toString());
		});
	}
}
