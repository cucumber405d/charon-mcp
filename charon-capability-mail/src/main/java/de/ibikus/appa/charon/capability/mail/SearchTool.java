package de.ibikus.appa.charon.capability.mail;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolResult;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** {@code mail.search}. */
final class SearchTool extends MailTool<SearchTool.Input, MailboxReader.Hits> {

	private static final int DEFAULT_LIMIT = 20;
	private static final String DAY = "\\d{4}-\\d{2}-\\d{2}";

	record Input(@JsonPropertyDescription("Folder; without it the first one") String folder,
			@Size(max = 200) @JsonPropertyDescription("Part of the text, the subject or the sender") String text,
			@Size(max = 200) @JsonPropertyDescription("Part of the sender's name or address") String from,
			@Size(max = 200) @JsonPropertyDescription("Part of a recipient's name or address") String to,
			@Size(max = 200) @JsonPropertyDescription("Part of the subject") String subject,
			@Pattern(regexp = DAY) @JsonPropertyDescription("Received on this day or later, YYYY-MM-DD") String since,
			@Pattern(regexp = DAY) @JsonPropertyDescription("Received before this day, YYYY-MM-DD") String before,
			@JsonPropertyDescription("true: only unread, false: only read mails") Boolean unread,
			@Min(1) @JsonPropertyDescription("Maximum number of mails, by default " + DEFAULT_LIMIT) Integer limit) {
	}

	private final MailboxReader mailbox;
	private final int maxResults;

	SearchTool(MailboxReader mailbox, int maxResults) {
		super(reading("mail.search", "Search mail", "Finds mails that meet all given conditions, the newest first, without "
				+ "their text. Folders: " + String.join(", ", mailbox.folders()) + "."), Input.class,
				MailboxReader.Hits.class);
		this.mailbox = mailbox;
		this.maxResults = maxResults;
	}

	@Override
	public ToolResult<MailboxReader.Hits> call(Input input, ToolContext context) {
		return ToolResult.of(mailbox.search(new MailQuery(
				blankToNull(input.folder()) == null ? mailbox.folders().getFirst() : input.folder(),
				blankToNull(input.text()), blankToNull(input.from()), blankToNull(input.to()), blankToNull(input.subject()),
				day(input.since()), day(input.before()), input.unread(),
				Math.min(input.limit() == null ? DEFAULT_LIMIT : input.limit(), maxResults))));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value;
	}

	private static LocalDate day(String value) {
		try {
			return value == null ? null : LocalDate.parse(value);
		} catch (DateTimeParseException e) {
			throw new MailException("There is no such day: " + value, e);
		}
	}
}
