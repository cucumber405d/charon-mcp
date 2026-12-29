package de.ibikus.mcpserver.tools.impl;

import de.ibikus.mcpserver.tools.FileTool;
import de.ibikus.mcpserver.tools.ToolRiskLevel;
import de.ibikus.mcpserver.sandbox.SandboxServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class CreateFileTool implements FileTool<CreateFileTool.CreateFileInput> {

	private final SandboxServiceImpl sandboxService;

	@Autowired
	public CreateFileTool(SandboxServiceImpl sandboxService) {
		this.sandboxService = sandboxService;
	}

	@Override
	public String getName() {
		return "fs.create_file";
	}

	@Override
	public String getDescription() {
		return "Creates a new file in the sandbox.";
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
	public Class<CreateFileInput> getInputType() {
		return CreateFileInput.class;
	}

	public Object execute(CreateFileInput input) {
		sandboxService.createFile(input.getPath(), input.getContent());
		return null;
	}

	public static class CreateFileInput {
		private String path;
		private String content;

		public String getPath() {
			return path;
		}

		public void setPath(String path) {
			this.path = path;
		}

		public String getContent() {
			return content;
		}

		public void setContent(String content) {
			this.content = content;
		}
	}

}
