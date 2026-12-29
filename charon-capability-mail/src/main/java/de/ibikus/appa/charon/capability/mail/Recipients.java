package de.ibikus.appa.charon.capability.mail;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;

/** Who may get mail. */
final class Recipients {

	private static final String EVERYBODY = "*";

	private final Set<String> allowed;

	/** @param allowed addresses, domains like {@code @example.com}, or {@code *} */
	Recipients(List<String> allowed) {
		this.allowed = allowed.stream().map(String::strip).filter(entry -> !entry.isEmpty())
				.map(entry -> entry.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
		if (this.allowed.isEmpty()) {
			throw new IllegalArgumentException("charon.capabilities.mail.send.allowed-recipients is empty; * allows everybody");
		}
		this.allowed.stream().filter(entry -> !entry.equals(EVERYBODY) && !entry.contains("@")).findFirst()
				.ifPresent(entry -> {
					throw new IllegalArgumentException(
							"charon.capabilities.mail.send.allowed-recipients: write a domain as @" + entry);
				});
	}

	void check(OutgoingMail mail) {
		List<String> refused = Stream.concat(mail.to().stream(), mail.cc().stream()).filter(address -> !allows(address))
				.toList();
		if (!refused.isEmpty()) {
			throw new MailException("Nothing was sent: the operator does not allow mail to " + String.join(", ", refused));
		}
	}

	private boolean allows(String address) {
		String plain = parse(address).getAddress().toLowerCase(Locale.ROOT);
		return allowed.contains(EVERYBODY) || allowed.contains(plain)
				|| allowed.contains(plain.substring(plain.lastIndexOf('@')));
	}

	/** Exactly one plain address: no name that could pretend to be another person, no list, no group. */
	static InternetAddress parse(String address) {
		try {
			InternetAddress parsed = new InternetAddress(address, true);
			if (parsed.getAddress().equals(address) && address.matches("[^\\s@\"<>()\\[\\]:;,\\\\]+@[^\\s@\"<>()\\[\\]:;,\\\\]+")) {
				return parsed;
			}
		} catch (AddressException e) {
			// Refused below
		}
		throw new MailException("Not a plain mail address: " + address);
	}
}
