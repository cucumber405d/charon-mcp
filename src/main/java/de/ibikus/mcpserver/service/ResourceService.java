package de.ibikus.mcpserver.service;

import org.springframework.stereotype.Service;

import de.ibikus.mcpserver.dto.ResourceDto;
import de.ibikus.mcpserver.sandbox.FileInfo;
import de.ibikus.mcpserver.sandbox.SandboxService;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ResourceService {

	private static final String FS_URI_PREFIX = "mcp://fs/";

	private final SandboxService sandboxService;

	public ResourceService(SandboxService sandboxService) {
		this.sandboxService = sandboxService;
	}

	/**
	 * MCP: resources/list
	 */
	public List<ResourceDto> listResources(String path) {
		try {
			return sandboxService.listFiles(path).stream().map(this::toResourceDto).toList();
		} catch (IOException e) {
			 throw new RuntimeException(e);
		}
	}

	/**
	 * MCP: resources/read
	 */
	public String readAsText(String uri) {
		// ожидаем uri вида: mcp://fs/a.txt
		String path = normalizeFsUri(uri);
		try {
			return sandboxService.readFile(path);
		} catch (IOException e) {
			e.printStackTrace();
			return null;
		}
	}
	
	public String readDbAsText(String uri) {
		// ожидаем uri вида: mcp://fs/a.txt
		return "STUB";
	}

	private ResourceDto toResourceDto(FileInfo file) {
		ResourceDto dto = new ResourceDto();
		dto.setUri(FS_URI_PREFIX + file.getPath());
		dto.setName(file.getName());
		dto.setDirectory(file.isDirectory());
		dto.setMimeType(file.isDirectory() ? "inode/directory" : "text/plain");
		dto.setDescription(file.isDirectory() ? "Directory" : "File");
		return dto;
	}

	private String normalizeFsUri(String uri) {
		if (uri == null || uri.isBlank()) {
			throw new IllegalArgumentException("uri must not be blank");
		}
		if (!uri.startsWith(FS_URI_PREFIX)) {
			throw new IllegalArgumentException("Unsupported uri scheme. Expected prefix: " + FS_URI_PREFIX);
		}
		String path = uri.substring(FS_URI_PREFIX.length()).trim();

		// normalize separators for Windows clients; sandbox resolver normalizes too
		path = path.replace('\\', '/');

		if (path.isBlank()) {
			// разрешим чтение "корня" позже как list; сейчас это ошибка для read
			throw new IllegalArgumentException("Empty fs uri path");
		}
		return path;
	}
}
