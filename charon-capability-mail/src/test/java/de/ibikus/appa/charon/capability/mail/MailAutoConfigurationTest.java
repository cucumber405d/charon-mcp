package de.ibikus.appa.charon.capability.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;

class MailAutoConfigurationTest {

	private final ApplicationContextRunner off = new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(MailAutoConfiguration.class));
	private final ApplicationContextRunner on = off.withPropertyValues("charon.capabilities.mail.enabled=true",
			"charon.capabilities.mail.imap.host=localhost", "charon.capabilities.mail.imap.username=dante");

	@Test
	void isOffByDefault() {
		off.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(McpTool.class));
	}

	@Test
	void startsWithoutTheServerAndOffersOnlyReadingTools() {
		on.run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBeansOfType(McpTool.class).values()).hasSize(2).allSatisfy(tool -> {
				assertThat(tool.descriptor().risk()).isEqualTo(RiskLevel.READ);
				assertThat(tool.descriptor().requiredScopes()).containsExactly("mail:read");
			});
		});
	}

	@Test
	void writingNeedsItsOwnSwitches() {
		var from = on.withPropertyValues("charon.capabilities.mail.from=dante@example.com");
		from.withPropertyValues("charon.capabilities.mail.drafts.enabled=true").run(context -> {
			ToolDescriptor draft = context.getBean("mailCreateDraft", McpTool.class).descriptor();
			assertThat(draft.risk()).isEqualTo(RiskLevel.WRITE);
			assertThat(draft.requiredScopes()).containsExactly("mail:write");
			assertThat(context).doesNotHaveBean("mailSend");
		});
		var send = from.withPropertyValues("charon.capabilities.mail.send.enabled=true",
				"charon.capabilities.mail.send.smtp.host=localhost");
		send.withPropertyValues("charon.capabilities.mail.send.allowed-recipients=@example.com").run(context -> {
			ToolDescriptor tool = context.getBean("mailSend", McpTool.class).descriptor();
			assertThat(tool.risk()).isEqualTo(RiskLevel.DESTRUCTIVE);
			assertThat(tool.alwaysApproved()).isTrue();
			assertThat(tool.requiredScopes()).containsExactly("mail:send");
		});
		send.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("allowed-recipients"));
	}

	@Test
	void incompleteSettingsAreRefused() {
		off.withPropertyValues("charon.capabilities.mail.enabled=true")
				.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("imap.host"));
		on.withPropertyValues("charon.capabilities.mail.folders=")
				.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("folders"));
		on.withPropertyValues("charon.capabilities.mail.drafts.enabled=true")
				.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("mail.from"));
	}

	@Test
	void settingsArePrintedWithoutPasswords() {
		on.withPropertyValues("charon.capabilities.mail.imap.password=secret-imap",
				"charon.capabilities.mail.send.smtp.password=secret-smtp").run(context -> assertThat(
						context.getBean(MailProperties.class).toString()).contains("localhost", "INBOX")
						.doesNotContain("secret"));
	}

	@Test
	void anotherImplementationNeedsNoServer() {
		MailboxReader mailbox = mock(MailboxReader.class);
		when(mailbox.folders()).thenReturn(List.of("All"));
		off.withPropertyValues("charon.capabilities.mail.enabled=true").withBean(MailboxReader.class, () -> mailbox)
				.run(context -> assertThat(context).hasNotFailed().hasSingleBean(MailboxReader.class));
	}
}
