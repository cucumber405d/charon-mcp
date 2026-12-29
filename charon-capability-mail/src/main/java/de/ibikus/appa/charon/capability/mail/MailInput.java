package de.ibikus.appa.charon.capability.mail;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A mail to write; short enough for a person to read it as a whole before approving. */
record MailInput(
		@NotEmpty @Size(max = 10) @JsonPropertyDescription("Recipients, plain addresses without names") List<String> to,
		@Size(max = 10) @JsonPropertyDescription("Recipients of a copy, plain addresses") List<String> cc,
		@NotBlank @Size(max = 200) @Pattern(regexp = "[^\\r\\n]*") @JsonPropertyDescription("Subject, one line") String subject,
		@NotBlank @Size(max = 5_000) @JsonPropertyDescription("Plain text") String text) {

	OutgoingMail toMail() {
		return new OutgoingMail(to, cc, subject, text);
	}
}
