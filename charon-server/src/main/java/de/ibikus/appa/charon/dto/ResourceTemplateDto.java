package de.ibikus.appa.charon.dto;

/**
 * MCP ResourceTemplate DTO. Beschreibt eine Familie von adressierbaren
 * Ressourcen über ein URI-Template. Enthält keine Schema- oder UI-Metadaten.
 */
public class ResourceTemplateDto {
	private String uriTemplate; // URI-Muster mit Variablen, z.B. "mcp://fs/{path}"
	private String name; // Menschlich lesbarer Anzeigename
	private String description; // Beschreibung und Constraints für URI-Variablen
	private String mimeType; // Repräsentationshinweis (z.B. "text/plain")

	public String getUriTemplate() {
		return uriTemplate;
	}

	public void setUriTemplate(String uriTemplate) {
		this.uriTemplate = uriTemplate;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}

	public String getMimeType() {
		return mimeType;
	}

	public void setMimeType(String mimeType) {
		this.mimeType = mimeType;
	}
}
