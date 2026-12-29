package de.ibikus.appa.charon.dto;

//MCP Resource DTO.
//Represents a read-only resource exposed via MCP (resources/list, resources/read).
//Fields should be JSON-serializable and protocol-oriented, not filesystem-specific.
//Typical fields:
//- uri: unique MCP URI (e.g. mcp://fs/a.txt)
//- name: human-readable name
//- mimeType: content type (e.g. text/plain, inode/directory)
//- directory: true if resource represents a directory
public class ResourceDto {
	private String uri;
	private String name;
	private String mimeType;
	private boolean directory;
	private String description;

	public String getUri() {
		return uri;
	}

	public void setUri(String uri) {
		this.uri = uri;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getMimeType() {
		return mimeType;
	}

	public void setMimeType(String mimeType) {
		this.mimeType = mimeType;
	}

	public boolean isDirectory() {
		return directory;
	}

	public void setDirectory(boolean directory) {
		this.directory = directory;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

}
