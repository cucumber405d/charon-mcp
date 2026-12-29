package de.ibikus.appa.charon.capability.mail;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecipientsTest {

	private final Recipients recipients = new Recipients(List.of("@example.com", "Ada@other.example"));

	private static OutgoingMail to(String address) {
		return new OutgoingMail(List.of(address), null, "s", "t");
	}

	@ParameterizedTest
	@ValueSource(strings = { "bob@example.com", "BOB@EXAMPLE.COM", "ada@other.example" })
	void allowed(String address) {
		assertThatCode(() -> recipients.check(to(address))).doesNotThrowAnyException();
	}

	@ParameterizedTest
	@ValueSource(strings = { "bob@other.example", "bob@evil-example.com", "bob@sub.example.com", "Bob <bob@example.com>",
			"bob@evil.example,ada@example.com", "\"x@evil.example\"@example.com", "x%evil.example", "bob@example.com\r\nBcc: x@y.z",
			"g:bob@example.com;", "" })
	void refused(String address) {
		assertThatThrownBy(() -> recipients.check(to(address))).isInstanceOf(MailException.class);
	}

	@Test
	void copiesAreCheckedToo() {
		assertThatThrownBy(() -> recipients.check(new OutgoingMail(List.of("bob@example.com"), List.of("x@evil.example"), "s", "t")))
				.hasMessageContaining("x@evil.example");
	}

	@Test
	void theListMustBeExplicit() {
		assertThatThrownBy(() -> new Recipients(List.of(" "))).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new Recipients(List.of("example.com"))).hasMessageContaining("@example.com");
		assertThatCode(() -> new Recipients(List.of("*")).check(to("a@b.example"))).doesNotThrowAnyException();
	}
}
