package de.ibikus.appa.charon.capability.mail;

/** There is no such mail (any more). */
class MailNotFoundException extends MailException {

	private static final long serialVersionUID = 1L;

	MailNotFoundException(String folder, long uid) {
		super("There is no mail " + uid + " in " + folder);
	}
}
