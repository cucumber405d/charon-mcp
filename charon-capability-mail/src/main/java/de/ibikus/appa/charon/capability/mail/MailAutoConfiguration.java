package de.ibikus.appa.charon.capability.mail;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.prompt.PromptProvider;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.tool.McpTool;

/** Adds the mail capability if {@code charon.capabilities.mail.enabled=true}. */
@AutoConfiguration(beforeName = "de.ibikus.appa.charon.autoconfigure.CharonMcpAutoConfiguration")
@ConditionalOnProperty(name = "charon.capabilities.mail.enabled", havingValue = "true")
@EnableConfigurationProperties(MailProperties.class)
public class MailAutoConfiguration {

	/** Lazy, like the next two: an application with its own implementations needs no mail server here. */
	@Bean
	@Lazy
	MailSessions mailSessions(MailProperties properties) {
		return new MailSessions(properties);
	}

	@Bean
	@Lazy
	@ConditionalOnMissingBean(MailboxReader.class)
	ImapMailboxReader mailboxReader(MailSessions sessions, MailProperties properties) {
		return new ImapMailboxReader(sessions, properties);
	}

	/** Created only if one of the writing tools needs it. */
	@Bean
	@Lazy
	@ConditionalOnMissingBean(MailSender.class)
	SmtpMailSender mailSender(MailSessions sessions, MailProperties properties) {
		return new SmtpMailSender(sessions, properties);
	}

	@Bean
	McpTool<?, ?> mailSearch(MailboxReader mailbox, MailProperties properties) {
		return new SearchTool(mailbox, properties.maxResults());
	}

	@Bean
	McpTool<?, ?> mailRead(MailboxReader mailbox) {
		return new ReadTool(mailbox);
	}

	@Bean
	@ConditionalOnProperty(name = "charon.capabilities.mail.drafts.enabled", havingValue = "true")
	McpTool<?, ?> mailCreateDraft(MailSender sender) {
		return new CreateDraftTool(sender);
	}

	@Bean
	@ConditionalOnProperty(name = "charon.capabilities.mail.send.enabled", havingValue = "true")
	McpTool<?, ?> mailSend(MailSender sender) {
		return new SendTool(sender);
	}

	@Bean
	ResourceProvider mailResources(MailboxReader mailbox) {
		return new MailResourceProvider(mailbox);
	}

	@Bean
	PromptProvider mailPrompts(MailboxReader mailbox) {
		return new MailPrompts(mailbox);
	}

	@Bean
	CompletionProvider mailCompletion(MailboxReader mailbox) {
		return new MailCompletion(mailbox);
	}
}
