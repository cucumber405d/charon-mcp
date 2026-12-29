package de.ibikus.mcpserver.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class SchemaDto {
	private String tool;
	private JsonNode inputSchema;
	private JsonNode outputSchema;

	public SchemaDto() {
		// No-Args-Konstruktor
	}

	public SchemaDto(String tool, JsonNode inputSchema, JsonNode outputSchema) {
		this.tool = tool;
		this.inputSchema = inputSchema;
		this.outputSchema = outputSchema;
	}

	public String getTool() {
		return tool;
	}

	public void setTool(String tool) {
		this.tool = tool;
	}

	public JsonNode getInputSchema() {
		return inputSchema;
	}

	public void setInputSchema(JsonNode inputSchema) {
		this.inputSchema = inputSchema;
	}

	public JsonNode getOutputSchema() {
		return outputSchema;
	}

	public void setOutputSchema(JsonNode outputSchema) {
		this.outputSchema = outputSchema;
	}
}
