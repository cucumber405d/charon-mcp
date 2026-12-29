package de.ibikus.mcpserver.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class ToolDto {
	private String name;
	private String description;
	private boolean readOnly;
	private JsonNode inputSchema;

	public ToolDto() {
		// No-Args-Konstruktor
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

	public boolean isReadOnly() {
		return readOnly;
	}

	public void setReadOnly(boolean readOnly) {
		this.readOnly = readOnly;
	}

	public JsonNode getInputSchema() {
		return inputSchema;
	}

	public void setInputSchema(JsonNode inputSchema) {
		this.inputSchema = inputSchema;
	}
}
