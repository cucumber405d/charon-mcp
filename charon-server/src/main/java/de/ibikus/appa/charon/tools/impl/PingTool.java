package de.ibikus.appa.charon.tools.impl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import de.ibikus.appa.charon.sandbox.SandboxService;
import de.ibikus.appa.charon.tools.FileTool;
import de.ibikus.appa.charon.tools.ToolRiskLevel;

@Component
public class PingTool implements FileTool<PingTool.PingInput> {
	
	public static record PingInput() {}

	private final SandboxService sandboxService;

	@Autowired
	public PingTool(SandboxService sandboxService) {
		this.sandboxService = sandboxService;
	}
	

	@Override
	public String getName() {
		return "ping";
	}

	@Override
	public String getDescription() {
		return "Gettit ping";
	}

	@Override
	public ToolRiskLevel getRiskLevel() {
		return ToolRiskLevel.CONTROLLED;
	}

	@Override
	public boolean isReadOnly() {
		return false;
	}

	@Override
	public Class<PingInput> getInputType() {
		return PingInput.class;
	}

	@Override
	public String execute(PingInput input) {
	    return "pong-pong-pong";
	}

}
