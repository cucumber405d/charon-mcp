package de.ibikus.appa.charon.core.session;

import tools.jackson.databind.node.ObjectNode;

/** Takes messages that belong to a running request, such as progress. Provided by the transport. */
@FunctionalInterface
public interface MessageSink {

	/** For transports or clients that cannot receive messages before the response. */
	MessageSink NONE = message -> {
	};

	/** Sends the message or drops it if the client can no longer receive it; never throws. */
	void send(ObjectNode message);
}
