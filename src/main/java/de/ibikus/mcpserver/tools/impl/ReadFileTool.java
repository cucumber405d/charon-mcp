package de.ibikus.mcpserver.tools.impl;

import de.ibikus.mcpserver.tools.FileTool;
import de.ibikus.mcpserver.tools.ToolRiskLevel;
import de.ibikus.mcpserver.sandbox.SandboxServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Tool zum Lesen einer UTF-8-Textdatei aus dem Sandbox-Verzeichnis.
 */
@Component
public class ReadFileTool implements FileTool<ReadFileTool.ReadFileInput> {

	private final SandboxServiceImpl sandboxService;

	@Autowired
	public ReadFileTool(SandboxServiceImpl sandboxService) {
		this.sandboxService = sandboxService;
	}

	@Override
	public String getName() {
		return "fs.read_file";
	}

	@Override
	public String getDescription() {
		return "Reads a UTF-8 text file from the sandbox directory.";
	}

	@Override
	public ToolRiskLevel getRiskLevel() {
		return ToolRiskLevel.SAFE;
	}
	
	@Override
	public boolean isReadOnly() {
		return false;
	}

	@Override
	public Class<ReadFileInput> getInputType() {
		return ReadFileInput.class;
	}

	/**
	 * Liest den Inhalt einer Datei aus dem Sandbox-Verzeichnis.
	 * 
	 * @param input Eingabeobjekt mit dem Pfad
	 * @return Dateiinhalt als String
	 * @throws IOException bei Lesefehlern
	 */
	@Override
	public String execute(ReadFileInput input) {
	    return sandboxService.readFile(input.getPath());
	}

	/**
	 * Eingabeobjekt für das Lesen einer Datei.
	 */
	public static class ReadFileInput {
		private String path;

		public String getPath() {
			return path;
		}

		public void setPath(String path) {
			this.path = path;
		}
	}

	
}
