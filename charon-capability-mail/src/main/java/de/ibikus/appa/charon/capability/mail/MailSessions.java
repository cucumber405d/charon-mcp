package de.ibikus.appa.charon.capability.mail;

import java.util.Properties;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.Transport;

/** Connections to the mail servers: a new one for every operation, but only a few at the same time. */
final class MailSessions {

	/** Something to do with an open mailbox. */
	@FunctionalInterface
	interface Work<T> {
		T with(Store store) throws MessagingException;
	}

	private static final Logger log = LoggerFactory.getLogger(MailSessions.class);
	/** Mail servers usually allow 10 to 20 connections of one user. */
	private static final int CONNECTIONS = 4;

	private final MailProperties properties;
	private final Session imap;
	private final Session smtp;
	private final Semaphore free = new Semaphore(CONNECTIONS, true);

	MailSessions(MailProperties properties) {
		this.properties = properties;
		require(properties.imap().host(), "imap.host");
		require(properties.imap().username(), "imap.username");
		imap = session("imap", properties.imap());
		if (properties.send().enabled()) {
			require(properties.send().smtp().host(), "send.smtp.host");
			smtp = session("smtp", properties.send().smtp());
		} else {
			smtp = null;
		}
	}

	private static void require(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("charon.capabilities.mail." + name + " is missing");
		}
	}

	private Session session(String protocol, MailProperties.Server server) {
		String prefix = "mail." + protocol + ".";
		String timeout = Long.toString(properties.timeout().toMillis());
		Properties values = new Properties();
		values.setProperty(prefix + "connectiontimeout", timeout);
		values.setProperty(prefix + "timeout", timeout);
		values.setProperty(prefix + "writetimeout", timeout);
		values.setProperty(prefix + "ssl.checkserveridentity", "true");
		// Reading must not mark a mail as read
		values.setProperty(prefix + "peek", "true");
		switch (server.security()) {
		case TLS -> values.setProperty(prefix + "ssl.enable", "true");
		case STARTTLS -> {
			values.setProperty(prefix + "starttls.enable", "true");
			values.setProperty(prefix + "starttls.required", "true");
		}
		case NONE -> log.warn("The connection to the {} server is not encrypted", protocol);
		}
		return Session.getInstance(values);
	}

	<T> T mailbox(Work<T> work) {
		MailProperties.Server server = properties.imap();
		acquire();
		try (Store store = imap.getStore("imap")) {
			store.connect(server.host(), port(server, 993, 143), server.username(), server.password());
			return work.with(store);
		} catch (AuthenticationFailedException e) {
			throw new MailException("The mail server refused the login of this server", e);
		} catch (MessagingException e) {
			throw new MailException("The mailbox is not available or could not answer", e);
		} finally {
			free.release();
		}
	}

	private void acquire() {
		try {
			if (!free.tryAcquire(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
				throw new MailException("Too many requests to the mailbox at the same time; try again later");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new MailException("Interrupted", e);
		}
	}

	/** @return an open connection; if this fails, nothing was sent */
	Transport connectSmtp() {
		MailProperties.Server server = properties.send().smtp();
		boolean own = server.username() != null && !server.username().isBlank();
		MailProperties.Server account = own ? server : properties.imap();
		try {
			Transport transport = smtp.getTransport("smtp");
			transport.connect(server.host(), port(server, 465, 587), account.username(), account.password());
			return transport;
		} catch (MessagingException e) {
			throw new MailException("The mail was not sent: the mail server is not available or refused the login", e);
		}
	}

	private static int port(MailProperties.Server server, int tls, int other) {
		if (server.port() != 0) {
			return server.port();
		}
		return server.security() == MailProperties.Security.TLS ? tls : other;
	}
}
