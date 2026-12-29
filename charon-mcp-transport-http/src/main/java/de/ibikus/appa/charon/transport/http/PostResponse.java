package de.ibikus.appa.charon.transport.http;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.core.session.MessageSink;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.node.ObjectNode;

/**
 * The HTTP response to one JSON-RPC request. It stays a plain JSON response unless the handler sends a message
 * before the result; then it becomes an event stream that ends with the result.
 * <p>
 * A lost connection does not cancel the request: MCP wants an explicit {@code notifications/cancelled}.
 */
final class PostResponse implements MessageSink {

	private static final Logger log = LoggerFactory.getLogger(PostResponse.class);

	private final HttpServletResponse response;
	private final boolean acceptsStream;
	private SseStream stream;
	private boolean finished;

	PostResponse(HttpServletResponse response, boolean acceptsStream) {
		this.response = response;
		this.acceptsStream = acceptsStream;
	}

	@Override
	public synchronized void send(ObjectNode message) {
		if (finished || !acceptsStream) {
			return;
		}
		try {
			if (stream == null) {
				stream = new SseStream(response);
			}
			stream.send(message);
		} catch (IOException e) {
			log.debug("The client has closed the stream of its request");
			finished = true;
		}
	}

	/** @param result the JSON-RPC response; {@code null} if the request was cancelled and gets none */
	synchronized void finish(ObjectNode result) throws IOException {
		if (finished) {
			return;
		}
		finished = true;
		if (stream == null && result != null) {
			McpHttpController.writeJson(response, HttpServletResponse.SC_OK, result);
			return;
		}
		if (stream == null) {
			// HTTP needs a response even if JSON-RPC has none: an empty event stream
			stream = new SseStream(response);
		}
		if (result != null) {
			stream.send(result);
		}
	}
}
