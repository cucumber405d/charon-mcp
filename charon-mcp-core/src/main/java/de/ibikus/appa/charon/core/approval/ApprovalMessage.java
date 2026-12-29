package de.ibikus.appa.charon.core.approval;

import java.util.stream.Collectors;

import de.ibikus.appa.charon.core.tool.ToolCall;
import tools.jackson.databind.node.StringNode;

/**
 * The question a person decides on. The arguments come from the model, perhaps from a text that wants to deceive it: they
 * are written as JSON, one per line, so that none can pass for another line or hide a part of itself.
 */
final class ApprovalMessage {

	private static final int MAX_ARGUMENT = 10_000;

	private ApprovalMessage() {
	}

	static String of(ToolCall call) {
		String title = call.tool().title() == null ? "" : " (" + call.tool().title() + ")";
		String arguments = call.arguments().properties().stream()
				.map(entry -> "\n" + name(entry.getKey()) + ": " + shorten(visible(entry.getValue().toString())))
				.collect(Collectors.joining());
		return "Allow the tool " + call.tool().name() + title + " to run?" + arguments;
	}

	private static String name(String name) {
		return name.matches("\\w{1,100}") ? name : shorten(visible(StringNode.valueOf(name).toString()));
	}

	/** Characters without a shape of their own, for example those that reverse the direction of the text. */
	private static String visible(String json) {
		return json.codePoints().mapToObj(c -> switch (Character.getType(c)) {
		case Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
				Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED -> "\\u{%X}".formatted(c);
		default -> Character.toString(c);
		}).collect(Collectors.joining());
	}

	private static String shorten(String text) {
		return text.length() <= MAX_ARGUMENT ? text
				: text.substring(0, MAX_ARGUMENT) + "… (" + (text.length() - MAX_ARGUMENT) + " more characters not shown)";
	}
}
