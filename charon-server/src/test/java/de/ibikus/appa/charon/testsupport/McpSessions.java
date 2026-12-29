package de.ibikus.appa.charon.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Opens sessions for MockMvc tests. */
public final class McpSessions {

	public static final String INITIALIZE = "{\"jsonrpc\":\"2.0\",\"id\":0,\"method\":\"initialize\",\"params\":"
			+ "{\"protocolVersion\":\"2025-11-25\",\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}}";

	private McpSessions() {
	}

	public static String open(MockMvc mvc) throws Exception {
		return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content(INITIALIZE)).andReturn()
				.getResponse().getHeader("Mcp-Session-Id");
	}
}
