package de.ibikus.mcpserver.tools.impl;

import de.ibikus.mcpserver.tools.FileTool;
import de.ibikus.mcpserver.tools.ToolRiskLevel;
import de.ibikus.mcpserver.sandbox.SandboxServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class WriteFileTool implements FileTool<WriteFileTool.WriteFileInput> {

	private final SandboxServiceImpl sandboxService;

	@Autowired
	public WriteFileTool(SandboxServiceImpl sandboxService) {
		this.sandboxService = sandboxService;
	}

	@Override
	public String getName() {
		return "fs.write_file";
	}

	@Override
	public String getDescription() {
		return "Writes content to a file in the sandbox.";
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
	public Class<WriteFileInput> getInputType() {
		return WriteFileInput.class;
	}

	public Object execute(WriteFileInput input) {
		sandboxService.writeFile(input.getPath(), input.getContent());
		return null;
	}

	public static class WriteFileInput {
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
