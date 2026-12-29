package de.ibikus.appa.charon.capability.mail;

import java.util.List;

/** A plain text mail. The sender is not part of it: the configuration decides. */
public record OutgoingMail(List<String> to, List<String> cc, String subject, String text) {

	public OutgoingMail {
		to = List.copyOf(to);
		cc = cc == null ? List.of() : List.copyOf(cc);
	}
}
