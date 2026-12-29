package de.ibikus.appa.charon.transport.http;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import de.ibikus.appa.charon.core.session.MessageSink;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.node.ObjectNode;

/**
 * The HTTP response to one JSON-RPC request. It stays a plain JSON response unless something is sent before the
 * result; then it becomes an event stream that ends with the result.
 */
final class PostResponse implements MessageSink {

	private static final Logger log = LoggerFactory.getLogger(PostResponse.class);

	@FunctionalInterface
	private interface Write {
		void to(SseStream stream) throws IOException;
	}

	private final HttpServletResponse response;
	private final Runnable onDisconnect;
	private SseStream stream;
	private boolean finished;

	/** @param onDisconnect called when the client turns out to have closed the connection */
	PostResponse(HttpServletResponse response, Runnable onDisconnect) {
		this.response = response;
		this.onDisconnect = onDisconnect;
	}

	@Override
	public void send(ObjectNode message) {
		write(target -> target.send(message));
	}

	void keepAlive() {
		write(SseStream::keepAlive);
	}

	private void write(Write write) {
		synchronized (this) {
			if (finished) {
				return;
			}
			try {
				if (stream == null) {
					stream = new SseStream(response);
				}
				write.to(stream);
				return;
			} catch (IOException e) {
				log.debug("The client has closed the stream of its request");
				finished = true;
			}
		}
		onDisconnect.run();
	}

	/**
	 * @param result the JSON-RPC response; {@code null} if the request was cancelled and gets none
	 * @param status HTTP status, unless the event stream has already begun
	 */
	synchronized void finish(ObjectNode result, int status) throws IOException {
		if (finished) {
			return;
		}
		finished = true;
		if (stream == null && result != null) {
			McpHttpController.writeJson(response, status, result);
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
