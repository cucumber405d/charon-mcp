package de.ibikus.appa.charon.capability.mail;

import java.util.List;
import java.util.Set;

import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.resource.ResourceDescriptor;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.resource.ResourceTemplate;

/** Mails as resources. They are not listed one by one: {@code mail.search} finds them. */
final class MailResourceProvider implements ResourceProvider {

	private static final String TEXT = "text/plain";

	private final MailboxReader mailbox;

	MailResourceProvider(MailboxReader mailbox) {
		this.mailbox = mailbox;
	}

	@Override
	public String uriPrefix() {
		return MailUris.PREFIX;
	}

	@Override
	public Set<String> requiredScopes() {
		return Set.of(MailTool.READ_SCOPE);
	}

	@Override
	public List<ResourceDescriptor> list() {
		return List.of();
	}

	@Override
	public List<ResourceTemplate> templates() {
		return List.of(new ResourceTemplate(MailUris.TEMPLATE, "mail", "Mail", "A mail as plain text", TEXT));
	}

	@Override
	public List<ResourceContents> read(String uri) {
		MailUris.Address address = MailUris.parse(uri);
		if (!mailbox.folders().contains(address.folder())) {
			throw McpException.resourceNotFound(uri);
		}
		try {
			return List.of(ResourceContents.text(uri, TEXT, mailbox.read(address.folder(), address.uid()).toText()));
		} catch (MailNotFoundException e) {
			throw McpException.resourceNotFound(uri);
		} catch (MailException e) {
			throw new McpException(McpException.INTERNAL_ERROR, e.getMessage());
		}
	}
}
