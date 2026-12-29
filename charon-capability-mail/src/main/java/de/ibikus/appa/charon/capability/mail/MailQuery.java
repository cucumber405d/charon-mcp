package de.ibikus.appa.charon.capability.mail;

import java.time.LocalDate;

/**
 * What to search for; all conditions that are not {@code null} must be met.
 *
 * @param folder  a released folder
 * @param text    part of the text or of a header
 * @param from    part of the sender
 * @param to      part of a recipient
 * @param subject part of the subject
 * @param since   received on this day or later
 * @param before  received before this day
 * @param unread  {@code true} for only unread, {@code false} for only read mails
 * @param limit   most hits
 */
public record MailQuery(String folder, String text, String from, String to, String subject, LocalDate since,
		LocalDate before, Boolean unread, int limit) {
}
