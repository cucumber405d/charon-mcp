package de.ibikus.appa.charon.capability.mail;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.FolderNotFoundException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** Drafts go into the mailbox over IMAP, mail to others over SMTP. */
final class SmtpMailSender implements MailSender {

	private static final Logger log = LoggerFactory.getLogger(SmtpMailSender.class);

	private final MailSessions sessions;
	private final InternetAddress from;
	private final String draftsFolder;
	/** {@code null} if sending is switched off. */
	private final Recipients recipients;

	SmtpMailSender(MailSessions sessions, MailProperties properties) {
		this.sessions = sessions;
		String sender = properties.from() == null || properties.from().isBlank() ? properties.imap().username()
				: properties.from();
		try {
			from = Recipients.parse(sender);
		} catch (MailException e) {
			throw new IllegalArgumentException("charon.capabilities.mail.from must be a plain mail address");
		}
		draftsFolder = properties.drafts().folder();
		recipients = properties.send().enabled() ? new Recipients(properties.send().allowedRecipients()) : null;
	}

	@Override
	public String saveDraft(OutgoingMail mail) {
		return sessions.mailbox(store -> {
			MimeMessage message = message(mail);
			message.setFlag(Flags.Flag.DRAFT, true);
			message.setFlag(Flags.Flag.SEEN, true);
			Folder folder = store.getFolder(draftsFolder);
			try {
				folder.appendMessages(new Message[] { message });
			} catch (FolderNotFoundException e) {
				throw new MailException("The mail server has no folder " + draftsFolder, e);
			}
			return draftsFolder;
		});
	}

	@Override
	public void send(OutgoingMail mail) {
		if (recipients == null) {
			throw new MailException("Sending is switched off");
		}
		recipients.check(mail);
		MimeMessage message;
		try {
			message = message(mail);
		} catch (MessagingException e) {
			throw new MailException("The mail was not sent: it could not be created", e);
		}
		Transport transport = sessions.connectSmtp();
		try {
			transport.sendMessage(message, message.getAllRecipients());
		} catch (SendFailedException e) {
			throw new MailException("The mail was not sent: the mail server refused it", e);
		} catch (MessagingException e) {
			throw new MailException("The connection broke off; it is unknown whether the mail was sent. Do not repeat it "
					+ "without asking the user", e);
		} finally {
			close(transport);
		}
	}

	/** A failure here does not change what happened to the mail. */
	private static void close(Transport transport) {
		try {
			transport.close();
		} catch (MessagingException e) {
			log.debug("Closing the connection failed", e);
		}
	}

	private MimeMessage message(OutgoingMail mail) throws MessagingException {
		MimeMessage message = new MimeMessage((Session) null);
		message.setFrom(from);
		message.setRecipients(Message.RecipientType.TO, addresses(mail.to()));
		message.setRecipients(Message.RecipientType.CC, addresses(mail.cc()));
		message.setSubject(mail.subject(), StandardCharsets.UTF_8.name());
		message.setText(mail.text(), StandardCharsets.UTF_8.name());
		message.setSentDate(new Date());
		message.saveChanges();
		return message;
	}

	private static InternetAddress[] addresses(List<String> addresses) {
		return addresses.stream().map(Recipients::parse).toArray(InternetAddress[]::new);
	}
}
