package de.ibikus.appa.charon.api.tool;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Severity of a log message for the client (RFC 5424), in ascending order. */
public enum LogLevel {
	@JsonProperty("debug")
	DEBUG,
	@JsonProperty("info")
	INFO,
	@JsonProperty("notice")
	NOTICE,
	@JsonProperty("warning")
	WARNING,
	@JsonProperty("error")
	ERROR,
	@JsonProperty("critical")
	CRITICAL,
	@JsonProperty("alert")
	ALERT,
	@JsonProperty("emergency")
	EMERGENCY
}
