package de.ibikus.appa.charon.core.tool;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@code InputRequiredResult} of revision 2026-07-28: the tool has not run. The client answers the requests and repeats
 * the call with the answers and the state.
 *
 * @param inputRequests requests to the client, by a name that the server chooses
 * @param requestState  means something only to the server; comes back unchanged
 */
public record InputRequired(Map<String, ObjectNode> inputRequests, String requestState) implements ToolOutcome {

	@JsonProperty("resultType")
	String resultType() {
		return "input_required";
	}
}
