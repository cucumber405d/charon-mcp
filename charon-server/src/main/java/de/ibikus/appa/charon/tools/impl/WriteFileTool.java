package de.ibikus.appa.charon.tools.impl;

import de.ibikus.appa.charon.tools.FileTool;
import de.ibikus.appa.charon.tools.ToolRiskLevel;
import de.ibikus.appa.charon.sandbox.SandboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class WriteFileTool implements FileTool<WriteFileTool.WriteFileInput> {

	private final SandboxService sandboxService;

	@Autowired
	public WriteFileTool(SandboxService sandboxService) {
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
