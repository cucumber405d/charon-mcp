package de.ibikus.appa.charon.capability.ping;

import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;

/** The smallest possible tool: proves that calls reach the server. */
@Component
class PingTool implements McpTool<PingTool.Input, Void> {

	record Input() {
	}

	@Override
	public ToolDescriptor descriptor() {
		return new ToolDescriptor("ping", "Ping", "Answers with a fixed text. Use it to check the connection.",
				RiskLevel.READ);
	}

	@Override
	public Class<Input> inputType() {
		return Input.class;
	}

	@Override
	public Class<Void> outputType() {
		return Void.class;
	}

	@Override
	public ToolResult<Void> call(Input input, ToolContext context) {
		return ToolResult.text("pong-pong-pong");
	}
}
