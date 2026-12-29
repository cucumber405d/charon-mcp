package de.ibikus.appa.charon.core.rpc;

import tools.jackson.databind.node.ObjectNode;

/**
 * What a client of the {@link Era#MODERN} era adds when it repeats a request that needed more input. Not verified: it can
 * say anything.
 *
 * @param responses    the answers, by the name of the question
 * @param requestState the state the server has sent, {@code null} if this is not a repetition
 */
public record ClientInput(ObjectNode responses, String requestState) {

	/** @throws de.ibikus.appa.charon.api.error.McpException invalid params if a field has the wrong type */
	public static ClientInput of(ObjectNode params) {
		return new ClientInput(Params.optionalObject(params, "inputResponses"),
				Params.optionalString(params, "requestState"));
	}
}
