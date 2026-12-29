package de.ibikus.appa.charon.tools.impl;

import de.ibikus.appa.charon.tools.FileTool;
import de.ibikus.appa.charon.tools.ToolRiskLevel;
import de.ibikus.appa.charon.sandbox.SandboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class CreateFileTool implements FileTool<CreateFileTool.CreateFileInput> {

	private final SandboxService sandboxService;

	@Autowired
	public CreateFileTool(SandboxService sandboxService) {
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
