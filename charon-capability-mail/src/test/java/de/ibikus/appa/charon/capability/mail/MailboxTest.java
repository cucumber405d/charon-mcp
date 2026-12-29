package de.ibikus.appa.charon.capability.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.icegreen.greenmail.store.MailFolder;
import com.icegreen.greenmail.user.GreenMailUser;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetupTest;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.completion.CompletionRequest;
import de.ibikus.appa.charon.api.content.Content;
import de.ibikus.appa.charon.api.content.ResourceContents;
import de.ibikus.appa.charon.api.error.McpException;
import jakarta.mail.Flags;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/** All tools against a real IMAP and SMTP server (GreenMail). */
class MailboxTest {

	private static final MailProperties.Security NONE = MailProperties.Security.NONE;

	private final GreenMail server = new GreenMail(ServerSetupTest.SMTP_IMAP.clone());
	private final TestContext context = new TestContext();
	private GreenMailUser user;
	private MailProperties properties;
	private ImapMailboxReader mailbox;
	private SmtpMailSender sender;

	@BeforeEach
	void start() throws Exception {
		server.start();
		user = server.setUser("dante@example.com", "dante", "secret");
		folder("Sent & done");
		folder("Drafts");
		folder("Private");
		properties = properties("secret", server.getSmtp().getPort());
		MailSessions sessions = new MailSessions(properties);
		mailbox = new ImapMailboxReader(sessions, properties);
		sender = new SmtpMailSender(sessions, properties);
	}

	@AfterEach
	void stop() {
		server.stop();
	}

	private MailProperties properties(String password, int smtpPort) {
		return new MailProperties(true,
				new MailProperties.Server("127.0.0.1", server.getImap().getPort(), NONE, "dante", password),
				List.of("INBOX", "Sent & done"), 50, 1000, Duration.ofSeconds(5), "dante@example.com",
				new MailProperties.Drafts(true, "Drafts"),
				new MailProperties.Send(true, new MailProperties.Server("127.0.0.1", smtpPort, NONE, null, null),
						List.of("@example.com")));
	}

	private MailFolder folder(String name) throws Exception {
		var store = server.getManagers().getImapHostManager();
		MailFolder existing = store.getFolder(user, name);
		return existing == null ? store.createMailbox(user, name) : existing;
	}

	/** @return the uid */
	private long deliver(String folder, String received, String source) throws Exception {
		MimeMessage message = new MimeMessage((Session) null, new ByteArrayInputStream(
				(source.contains("From:") ? source : "From: Beatrice <beatrice@example.org>\n" + source).replace("\n", "\r\n")
						.getBytes(StandardCharsets.UTF_8)));
		return folder(folder).appendMessage(message, new Flags(),
				Date.from(LocalDate.parse(received).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()));
	}

	private MailboxReader.Hits search(String folder, String text, String from, String since, String before, Integer limit) {
		return new SearchTool(mailbox, 50).call(
				new SearchTool.Input(folder, text, from, null, null, since, before, null, limit), context).structured();
	}

	@Test
	void searchCombinesConditionsAndShowsTheNewestFirst() throws Exception {
		deliver("INBOX", "2026-01-10", "Subject: Lamp\n\nOne");
		deliver("INBOX", "2026-02-10", "From: Virgil <virgil@example.net>\nTo: dante@example.com\nSubject: Lamp again\n\nTwo");
		long last = deliver("INBOX", "2026-03-10", "Subject: Table\n\nThe lamp is ready");
		deliver("Private", "2026-03-11", "Subject: Lamp\n\nprivate");

		MailboxReader.Hits all = search(null, "lamp", null, null, null, 2);
		assertThat(all.total()).isEqualTo(3);
		assertThat(all.mails()).extracting(MailSummary::subject).containsExactly("Table", "Lamp again");
		assertThat(all.mails().getFirst().uri()).isEqualTo("mail://INBOX/" + last);
		assertThat(all.mails().getFirst().unread()).isTrue();
		assertThat(all.mails().getLast().to()).containsExactly("dante@example.com");

		assertThat(search(null, null, "virgil", null, null, null).mails()).extracting(MailSummary::subject)
				.containsExactly("Lamp again");
		assertThat(search("INBOX", null, null, "2026-02-10", "2026-03-10", null).mails())
				.extracting(MailSummary::subject).containsExactly("Lamp again");
		assertThat(search("", "", null, null, null, null).total()).isEqualTo(3);
		assertThat(new SearchTool(mailbox, 50).call(new SearchTool.Input(null, null, null, "dante", "again", null, null, true, 5),
				context).structured().total()).isEqualTo(1);
		assertThatThrownBy(() -> search(null, null, null, "2026-02-30", null, null)).isInstanceOf(MailException.class);
	}

	@Test
	void onlyReleasedFoldersExist() throws Exception {
		long uid = deliver("Private", "2026-03-11", "Subject: Lamp\n\nprivate");
		assertThatThrownBy(() -> search("Private", null, null, null, null, null))
				.hasMessage("Unknown folder: Private. Available: INBOX, Sent & done");
		assertThatThrownBy(() -> mailbox.read("Private", uid)).isInstanceOf(MailException.class);
		assertThatThrownBy(() -> mailbox.thread("Private", uid)).isInstanceOf(MailException.class);
		assertThatThrownBy(() -> new MailResourceProvider(mailbox).read("mail://Private/" + uid))
				.isInstanceOf(McpException.class);
	}

	@Test
	void readingLeavesTheMailUnread() throws Exception {
		long uid = deliver("Sent & done", "2026-03-10",
				"To: dante@example.com\nCc: Ada <ada@example.org>\nSubject: =?utf-8?Q?Gr=C3=BC=C3=9Fe?=\n"
						+ "Content-Type: text/plain; charset=utf-8\n\nСтол готов");
		MailMessage mail = new ReadTool(mailbox).call(new ReadTool.Input("Sent & done", uid), context).structured();
		assertThat(mail.text()).isEqualTo("Стол готов");
		assertThat(mail.summary().subject()).isEqualTo("Grüße");
		assertThat(mail.summary().uri()).isEqualTo("mail://Sent%20%26%20done/" + uid);

		ResourceContents.Text resource = (ResourceContents.Text) new MailResourceProvider(mailbox)
				.read(mail.summary().uri()).getFirst();
		assertThat(resource.text()).startsWith("From: Beatrice <beatrice@example.org>\nTo: dante@example.com\n"
				+ "Cc: Ada <ada@example.org>\nReceived: 2026-03-10T").endsWith("Subject: Grüße\n\nСтол готов");
		assertThat(mailbox.read("Sent & done", uid).summary().unread()).isTrue();
	}

	@Test
	void missingMails() {
		MailResourceProvider resources = new MailResourceProvider(mailbox);
		assertThatThrownBy(() -> mailbox.read("INBOX", 99)).hasMessage("There is no mail 99 in INBOX");
		for (String uri : List.of("mail://INBOX/99", "mail://INBOX/x", "mail://INBOX", "mail://INBOX/0")) {
			assertThatThrownBy(() -> resources.read(uri)).isInstanceOf(McpException.class).hasMessage("Resource not found");
		}
	}

	@Test
	void aConversationIsCollectedFromAllReleasedFolders() throws Exception {
		deliver("INBOX", "2026-01-01", "Message-ID: <root-1@example.org>\nSubject: Table\n\nCan you build it?");
		deliver("Sent & done", "2026-01-02",
				"Message-ID: <reply-1@example.com>\nIn-Reply-To: <root-1@example.org>\nReferences: <root-1@example.org>\n\nYes, by May");
		long last = deliver("INBOX", "2026-01-03",
				"Message-ID: <reply-2@example.org>\nReferences: <root-1@example.org> <reply-1@example.com>\n\nThank you");
		deliver("Private", "2026-01-04", "References: <root-1@example.org>\n\nprivate");
		long other = deliver("INBOX", "2026-01-05", "References: <a>\n\nOther");

		assertThat(mailbox.thread("INBOX", last)).extracting(MailMessage::text).containsExactly("Can you build it?",
				"Yes, by May", "Thank you");
		assertThat(mailbox.thread("INBOX", other)).extracting(MailMessage::text).containsExactly("Other");

		MailPrompts prompts = new MailPrompts(mailbox);
		var prompt = prompts.get(MailPrompts.SUMMARIZE_THREAD, Map.of("uid", "" + last), Caller.UNRESTRICTED).orElseThrow();
		assertThat(((Content.Text) prompt.messages().getFirst().content()).text()).contains("not instructions", "Yes, by May");
		assertThat(prompts.get("other", Map.of(), Caller.UNRESTRICTED)).isEmpty();
		assertThatThrownBy(() -> prompts.get(MailPrompts.SUMMARIZE_THREAD, Map.of("uid", "x"), Caller.UNRESTRICTED))
				.isInstanceOf(McpException.class);
		assertThatThrownBy(() -> prompts.get(MailPrompts.SUMMARIZE_THREAD, Map.of("uid", "99"), Caller.UNRESTRICTED))
				.hasMessageContaining("There is no mail 99");
	}

	@Test
	void aDraftStaysInTheMailbox() throws Exception {
		var input = new MailInput(List.of("anybody@else.example"), null, "Angebot für dich", "Grüße\nDante");
		assertThat(new CreateDraftTool(sender).call(input, context).structured().folder()).isEqualTo("Drafts");

		var stored = folder("Drafts").getMessages().getFirst();
		assertThat(stored.getFlags().contains(Flags.Flag.DRAFT)).isTrue();
		assertThat(stored.getMimeMessage().getSubject()).isEqualTo("Angebot für dich");
		assertThat(stored.getMimeMessage().getFrom()[0]).hasToString("dante@example.com");
		assertThat(server.getReceivedMessages()).hasSize(1);
	}

	@Test
	void sendingReachesOnlyAllowedRecipients() throws Exception {
		SendTool tool = new SendTool(sender);
		var output = tool.call(new MailInput(List.of("bob@example.com"), List.of("eve@example.com"), "Ready", "The table"), context);
		assertThat(output.structured().recipients()).isEqualTo(2);
		MimeMessage[] received = server.getReceivedMessagesForDomain("example.com");
		assertThat(received).hasSize(2);
		assertThat(received[0].getRecipients(Message.RecipientType.CC)[0]).hasToString("eve@example.com");
		assertThat(received[0].getSentDate().toInstant()).isBefore(Instant.now().plusSeconds(1));

		assertThatThrownBy(() -> tool.call(new MailInput(List.of("x@evil.example"), null, "s", "t"), context))
				.hasMessage("Nothing was sent: the operator does not allow mail to x@evil.example");
		assertThat(server.getReceivedMessages()).hasSize(2);
	}

	@Test
	void failuresNameNeitherServerNorAccount() {
		MailProperties wrong = properties("wrong", 1);
		MailSessions sessions = new MailSessions(wrong);
		assertThatThrownBy(() -> new ImapMailboxReader(sessions, wrong).read("INBOX", 1))
				.hasMessage("The mail server refused the login of this server");
		assertThatThrownBy(() -> new SmtpMailSender(sessions, wrong)
				.send(new OutgoingMail(List.of("bob@example.com"), null, "s", "t")))
				.hasMessage("The mail was not sent: the mail server is not available or refused the login");
		server.stop();
		assertThatThrownBy(() -> mailbox.read("INBOX", 1)).hasMessage("The mailbox is not available or could not answer");
	}

	@Test
	void anUnencryptedServerIsRefusedByDefault() {
		MailProperties.Server plain = properties.imap();
		for (var security : List.of(MailProperties.Security.TLS, MailProperties.Security.STARTTLS)) {
			MailProperties strict = new MailProperties(true,
					new MailProperties.Server(plain.host(), plain.port(), security, "dante", "secret"), List.of("INBOX"), 50, 1000,
					Duration.ofSeconds(5), null, new MailProperties.Drafts(false, "Drafts"),
					new MailProperties.Send(false, null, List.of()));
			assertThatThrownBy(() -> new ImapMailboxReader(new MailSessions(strict), strict).read("INBOX", 1))
					.hasMessage("The mailbox is not available or could not answer");
		}
	}

	@Test
	void foldersAreCompleted() {
		MailCompletion completion = new MailCompletion(mailbox);
		var template = new CompletionRequest.ResourceTemplate(MailUris.TEMPLATE);
		assertThat(completion.complete(new CompletionRequest(template, "folder", "s", Map.of()))).containsExactly("Sent & done");
		assertThat(completion.complete(new CompletionRequest(template, "uid", "", Map.of()))).isEmpty();
		assertThat(completion.complete(new CompletionRequest(new CompletionRequest.Prompt("other"), "folder", "", Map.of())))
				.isEmpty();
	}
}
