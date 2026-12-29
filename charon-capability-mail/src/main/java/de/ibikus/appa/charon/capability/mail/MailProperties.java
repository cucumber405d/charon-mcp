package de.ibikus.appa.charon.capability.mail;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which mailbox clients may read and, if switched on, write to.
 *
 * @param enabled       {@code true} switches the capability on
 * @param imap          the server with the mailbox
 * @param folders       the released folders; clients do not see others
 * @param maxResults    upper limit for the hits of one search
 * @param maxTextLength a longer text is cut off
 * @param timeout       for connecting and for each answer of a server
 * @param from          the sender of drafts and sent mails; by default the user name for IMAP
 * @param drafts        the tool {@code mail.create_draft}
 * @param send          the tool {@code mail.send}
 */
@ConfigurationProperties(prefix = "charon.capabilities.mail")
public record MailProperties(@DefaultValue("false") boolean enabled, @DefaultValue Server imap,
		@DefaultValue("INBOX") List<String> folders, @DefaultValue("50") int maxResults,
		@DefaultValue("20000") int maxTextLength, @DefaultValue("15s") Duration timeout, String from,
		@DefaultValue Drafts drafts, @DefaultValue Send send) {

	/** How the connection is protected. */
	public enum Security {
		/** Encrypted from the start. */
		TLS,
		/** Encrypted by a command; without encryption the connection fails. */
		STARTTLS,
		/** Not encrypted: password and mails are readable on the way. Only for a server on the same computer. */
		NONE
	}

	/** @param port {@code 0} for the usual one */
	public record Server(String host, @DefaultValue("0") int port, @DefaultValue("TLS") Security security,
			String username, String password) {

		/** Without the password. */
		@Override
		public String toString() {
			return "Server[host=" + host + ", port=" + port + ", security=" + security + ", username=" + username + "]";
		}
	}

	/** @param folder must exist; it need not be released for reading */
	public record Drafts(@DefaultValue("false") boolean enabled, @DefaultValue("Drafts") String folder) {
	}

	/**
	 * @param smtp              without user name and password those for IMAP are used
	 * @param allowedRecipients addresses, or domains like {@code @example.com}; {@code *} stands for everybody
	 */
	public record Send(@DefaultValue("false") boolean enabled, @DefaultValue Server smtp,
			@DefaultValue List<String> allowedRecipients) {
	}
}
