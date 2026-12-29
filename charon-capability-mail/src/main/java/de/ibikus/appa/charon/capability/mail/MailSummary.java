package de.ibikus.appa.charon.capability.mail;

import java.time.Instant;
import java.util.List;

/**
 * A mail in a list.
 *
 * @param uid      number within the folder
 * @param uri      address as a resource
 * @param received when the server got it, {@code null} if unknown
 */
public record MailSummary(String folder, long uid, String uri, String from, List<String> to, String subject,
		Instant received, boolean unread) {
}
