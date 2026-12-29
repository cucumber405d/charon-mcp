package de.ibikus.appa.charon.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * How the server presents itself.
 *
 * @param instructions hints for the model on how to use this server
 * @param pageSize maximum number of entries in one page of a list result
 */
@ConfigurationProperties(prefix = "mcp.server")
@Validated
public record ServerProperties(@NotBlank @DefaultValue("charon") String name,
		@DefaultValue("Charon (Appa MCP server)") String title, @NotBlank @DefaultValue("dev") String version,
		String instructions, @Min(1) @DefaultValue("50") int pageSize) {
}
