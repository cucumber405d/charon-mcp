package de.ibikus.appa.charon.transport.http;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Writes server-sent events to a response. */
final class SseStream {

	private final OutputStream out;

	/** Commits the response as an event stream. */
	SseStream(HttpServletResponse response) throws IOException {
		response.setStatus(HttpServletResponse.SC_OK);
		response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
		response.setHeader("Cache-Control", "no-cache");
		// Reverse proxies such as nginx must not collect the events
		response.setHeader("X-Accel-Buffering", "no");
		response.flushBuffer();
		this.out = response.getOutputStream();
	}

	/** Compact JSON contains no line breaks, so one data line is enough. */
	void send(JsonNode message) throws IOException {
		write("event: message\ndata: " + message + "\n\n");
	}

	/** A comment: ignored by the client, but fails if the connection is gone. */
	void keepAlive() throws IOException {
		write(": keep-alive\n\n");
	}

	private void write(String text) throws IOException {
		out.write(text.getBytes(StandardCharsets.UTF_8));
		out.flush();
	}
}
