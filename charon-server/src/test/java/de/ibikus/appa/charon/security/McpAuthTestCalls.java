package de.ibikus.appa.charon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import de.ibikus.appa.charon.testsupport.McpSessions;

/** MCP requests with a Bearer credential, in a session of their own. */
final class McpAuthTestCalls {

	private final MockMvc mvc;
	private final String credential;
	private final String session;

	McpAuthTestCalls(MockMvc mvc, String credential) throws Exception {
		this.mvc = mvc;
		this.credential = credential;
		this.session = send(McpSessions.INITIALIZE, null).andReturn().getResponse().getHeader("Mcp-Session-Id");
	}

	ResultActions tool(String name, String arguments) throws Exception {
		return call("tools/call", "{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}");
	}

	ResultActions call(String method, String params) throws Exception {
		return send("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}", session);
	}

	private ResultActions send(String body, String sessionId) throws Exception {
		var request = post("/mcp").contentType(MediaType.APPLICATION_JSON).content(body).header("Authorization",
				"Bearer " + credential);
		return mvc.perform(sessionId == null ? request : request.header("Mcp-Session-Id", sessionId));
	}
}
