package de.ibikus.appa.charon.tools.impl;

import de.ibikus.appa.charon.tools.FileTool;
import de.ibikus.appa.charon.tools.ToolRiskLevel;
import de.ibikus.appa.charon.sandbox.SandboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DeleteFileTool implements FileTool<DeleteFileTool.DeleteFileInput> {

	private final SandboxService sandboxService;

	@Autowired
	public DeleteFileTool(SandboxService sandboxService) {
		this.sandboxService = sandboxService;
	}

	@Override
	public String getName() {
		return "fs.delete_file";
	}

	@Override
	public String getDescription() {
		return "Deletes a file in the sandbox.";
	}

	@Override
	public ToolRiskLevel getRiskLevel() {
		return ToolRiskLevel.DANGEROUS;
	}

	@Override
	public boolean isReadOnly() {
		return false;
	}

	@Override
	public Class<DeleteFileInput> getInputType() {
		return DeleteFileInput.class;
	}

	public Object execute(DeleteFileInput input) {
		sandboxService.deleteFile(input.getPath());
		return null;
	}

	public static class DeleteFileInput {
		private String path;

		public String getPath() {
			return path;
		}

		public void setPath(String path) {
			this.path = path;
		}
	}

}
