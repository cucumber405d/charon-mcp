package de.ibikus.mcpserver.tools.impl;

import de.ibikus.mcpserver.tools.FileTool;
import de.ibikus.mcpserver.tools.ToolRiskLevel;
import de.ibikus.mcpserver.sandbox.SandboxServiceImpl;
import de.ibikus.mcpserver.sandbox.FileInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool zum Auflisten von Dateien in einem Verzeichnis im Sandbox-Verzeichnis.
 */
@Component
public class ListFilesTool implements FileTool<ListFilesTool.ListFilesInput> {

	private final SandboxServiceImpl sandboxService;

	@Autowired
	public ListFilesTool(SandboxServiceImpl sandboxService) {
		this.sandboxService = sandboxService;
	}

	@Override
	public String getName() {
		return "fs.list_files";
	}

	@Override
	public String getDescription() {
		return "Lists files in a directory within the sandbox.";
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
	public Class<ListFilesInput> getInputType() {
		return ListFilesInput.class;
	}

	/**
	 * Listet die Dateien im angegebenen Verzeichnis auf.
	 *
	 * @param input Eingabeobjekt mit dem Pfad
	 * @return Liste von FileInfo
	 */	
	public List<Map<String, Object>> execute(ListFilesInput input) {
	    List<FileInfo> files = sandboxService.listFiles(input.getPath());
	    return files.stream()
	        .map(file -> {
	            Map<String, Object> m = new LinkedHashMap<>();
	            m.put("path", String.valueOf(file.getPath()));
	            m.put("name", file.getName());
	            m.put("size", file.getSize());
	            m.put("directory", file.isDirectory());
	            m.put("uri", "mcp://fs/" + file.getName()); // если хочешь совместить с resources
	            m.put("mimeType", file.getMimeType());
	            return m;
	        })
	        .toList();
	}


	/**
	 * Eingabeobjekt für das Auflisten von Dateien.
	 */
	public static class ListFilesInput {
		private String path;

		public String getPath() {
			return path;
		}

		public void setPath(String path) {
			this.path = path;
		}
	}

	
}
