package de.ibikus.appa.charon.capability.mail;

import java.util.List;
import java.util.Set;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.completion.CompletionRequest;

/** Suggests the released folders. */
final class MailCompletion implements CompletionProvider {

	private final MailboxReader mailbox;

	MailCompletion(MailboxReader mailbox) {
		this.mailbox = mailbox;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(MailTool.READ_SCOPE);
	}

	@Override
	public List<String> complete(CompletionRequest request) {
		boolean isOurs = switch (request.reference()) {
		case CompletionRequest.Prompt prompt -> prompt.name().equals(MailPrompts.SUMMARIZE_THREAD);
		case CompletionRequest.ResourceTemplate template -> template.uriTemplate().equals(MailUris.TEMPLATE);
		};
		if (!isOurs || !request.argument().equals("folder")) {
			return List.of();
		}
		return mailbox.folders().stream()
				.filter(folder -> folder.regionMatches(true, 0, request.value(), 0, request.value().length())).toList();
	}
}
