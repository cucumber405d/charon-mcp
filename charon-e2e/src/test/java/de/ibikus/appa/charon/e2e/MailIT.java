package de.ibikus.appa.charon.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;

/** From a mail to an answer. The test takes the part of the model. */
class MailIT {

	private static final GreenMail MAIL = new GreenMail(ServerSetupTest.SMTP_IMAP.clone());

	@TempDir
	private static Path directory;
	private static CharonProcess server;

	@BeforeAll
	static void start() throws Exception {
		MAIL.start();
		MAIL.setUser("dante@example.com", "dante", "mail-secret");
		String prefix = "--charon.capabilities.mail.";
		server = CharonProcess.start(directory, prefix + "enabled=true", prefix + "imap.host=127.0.0.1",
				prefix + "imap.port=" + MAIL.getImap().getPort(), prefix + "imap.security=NONE",
				prefix + "imap.username=dante", prefix + "imap.password=mail-secret", prefix + "from=dante@example.com",
				prefix + "send.enabled=true", prefix + "send.smtp.host=127.0.0.1",
				prefix + "send.smtp.port=" + MAIL.getSmtp().getPort(), prefix + "send.smtp.security=NONE",
				prefix + "send.allowed-recipients=@example.org",
				// Cannot switch off the question for mail.send
				"--mcp.tools.approval.risks=");
	}

	@AfterAll
	static void stop() throws Exception {
		if (server != null) {
			server.close();
		}
		MAIL.stop();
	}

	@Test
	void fromAMailToAnApprovedAnswer() throws Exception {
		GreenMailUtil.sendTextEmail("dante@example.com", "beatrice@example.org", "Table", "When is the table ready?",
				MAIL.getSmtp().getServerSetup());
		Map<String, Object> answer = Map.of("to", List.of("beatrice@example.org"), "subject", "Re: Table", "text", "In May");
		try (McpSyncClient client = McpClients.approving(server).build()) {
			client.initialize();
			assertThat(client.listTools().tools()).extracting(McpSchema.Tool::name).contains("mail.search", "mail.read", "mail.send")
					.doesNotContain("mail.create_draft");
			assertThat(McpClients.text(McpClients.call(client, "mail.search", Map.of("text", "table"))))
					.contains("mail://INBOX/1", "beatrice@example.org");
			assertThat(McpClients.text(McpClients.call(client, "mail.read", Map.of("folder", "INBOX", "uid", 1))))
					.contains("When is the table ready?");

			McpSchema.CallToolResult sent = McpClients.call(client, "mail.send", answer);
			assertThat(McpClients.text(sent)).isEqualTo("{\"recipients\":1}");
		}
		assertThat(MAIL.getReceivedMessagesForDomain("example.org")).singleElement()
				.satisfies(mail -> assertThat(mail.getSubject()).isEqualTo("Re: Table"));

		try (McpSyncClient client = McpClients.sdk(server, null).build()) {
			client.initialize();
			McpSchema.CallToolResult refused = McpClients.call(client, "mail.send", answer);
			assertThat(refused.isError()).isTrue();
			assertThat(McpClients.text(refused)).contains("a person must approve it");
		}
		assertThat(MAIL.getReceivedMessagesForDomain("example.org")).hasSize(1);
		assertThat(server.output()).contains("tool=mail.read risk=READ").doesNotContain("When is the table", "In May",
				"mail-secret", "beatrice");
	}
}
