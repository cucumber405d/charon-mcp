package de.ibikus.appa.charon.capability.mail;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import de.ibikus.appa.charon.capability.mail.MailMessage.Attachment;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.MimeUtility;
import jakarta.mail.internet.ParseException;

/**
 * The readable text of a mail. The mail comes from anybody, so the work is limited: depth, number of parts and bytes.
 * Attachments are only named; IMAP does not even transfer them.
 */
final class MessageText {

	private static final int MAX_DEPTH = 10;
	private static final int MAX_PARTS = 100;
	private static final int MAX_BYTES = 1_000_000;
	/** What a mail program does not show would be a good place for instructions to a model. */
	private static final String INVISIBLE = "script, style, template, title, [hidden], [style~=(?i)display\\s*:\\s*none], "
			+ "[style~=(?i)visibility\\s*:\\s*hidden], [style~=(?i)font-size\\s*:\\s*0(?![.\\d])]";

	private final StringBuilder text = new StringBuilder();
	private final List<Attachment> attachments = new ArrayList<>();
	private boolean truncated;
	private int parts;

	private MessageText() {
	}

	static MessageText of(Part message, int maxLength) throws MessagingException {
		MessageText result = new MessageText();
		try {
			result.add(message, 0);
		} catch (IOException e) {
			throw new MessagingException("Unreadable content", e);
		}
		if (result.text.length() > maxLength) {
			// Not between the two halves of a character
			result.text.setLength(Character.isHighSurrogate(result.text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength);
			result.truncated = true;
		}
		return result;
	}

	String text() {
		return text.toString();
	}

	boolean truncated() {
		return truncated;
	}

	List<Attachment> attachments() {
		return List.copyOf(attachments);
	}

	private void add(Part part, int depth) throws MessagingException, IOException {
		if (++parts > MAX_PARTS || depth > MAX_DEPTH) {
			truncated = true;
			return;
		}
		if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart multipart) {
			if (part.isMimeType("multipart/alternative")) {
				add(best(multipart), depth + 1);
				return;
			}
			for (int i = 0; i < multipart.getCount() && parts <= MAX_PARTS; i++) {
				add(multipart.getBodyPart(i), depth + 1);
			}
			return;
		}
		boolean attached = Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition()) || part.getFileName() != null;
		if (!attached && part.isMimeType("text/plain")) {
			append(read(part));
		} else if (!attached && part.isMimeType("text/html")) {
			append(toText(read(part)));
		} else {
			attachments.add(new Attachment(name(part), type(part), part.getSize()));
		}
	}

	/** The same content in several forms: plain text if there is one, otherwise the last, which is the richest. */
	private static Part best(Multipart alternatives) throws MessagingException {
		if (alternatives.getCount() == 0) {
			throw new MessagingException("Empty multipart/alternative");
		}
		for (int i = 0; i < alternatives.getCount(); i++) {
			if (alternatives.getBodyPart(i).isMimeType("text/plain")) {
				return alternatives.getBodyPart(i);
			}
		}
		return alternatives.getBodyPart(alternatives.getCount() - 1);
	}

	private void append(String addition) {
		if (!text.isEmpty() && !addition.isBlank()) {
			text.append("\n\n");
		}
		text.append(addition.strip());
	}

	private String read(Part part) throws MessagingException, IOException {
		try (InputStream input = part.getInputStream()) {
			byte[] bytes = input.readNBytes(MAX_BYTES);
			truncated |= input.read() != -1;
			return new String(bytes, charset(part)).replace("\r\n", "\n");
		}
	}

	private static Charset charset(Part part) throws MessagingException {
		try {
			String name = new ContentType(part.getContentType()).getParameter("charset");
			return name == null ? StandardCharsets.UTF_8 : Charset.forName(MimeUtility.javaCharset(name));
		} catch (ParseException | IllegalArgumentException e) {
			return StandardCharsets.UTF_8;
		}
	}

	private static String toText(String html) {
		Document document = Jsoup.parse(html);
		document.select(INVISIBLE).remove();
		document.select("p, div, tr, li, h1, h2, h3, h4, h5, h6, blockquote").after("\n");
		return document.wholeText().replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" ?\\n ?", "\n")
				.replaceAll("\\n{3,}", "\n\n");
	}

	private static String name(Part part) throws MessagingException {
		String name = part.getFileName();
		return name == null ? "unnamed" : decode(name);
	}

	private static String type(Part part) throws MessagingException {
		try {
			return new ContentType(part.getContentType()).getBaseType();
		} catch (ParseException e) {
			return "application/octet-stream";
		}
	}

	/** One line: a header must not be able to look like another one. */
	static String decode(String header) {
		String decoded;
		try {
			decoded = MimeUtility.decodeText(MimeUtility.unfold(header));
		} catch (UnsupportedEncodingException e) {
			decoded = header;
		}
		return decoded.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ").strip();
	}
}
