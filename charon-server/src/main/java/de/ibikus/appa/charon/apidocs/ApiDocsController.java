package de.ibikus.appa.charon.apidocs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ibikus.appa.charon.core.tool.ToolRegistry;

/**
 * The OpenAPI document and the page that shows it. Off by default: the document lists the tools without asking who wants
 * to know.
 */
@RestController
@ConditionalOnProperty(name = ApiDocsController.SWITCH, havingValue = "true")
class ApiDocsController {

	static final String SWITCH = "charon.api-docs.enabled";

	private final String document;

	ApiDocsController(@Value("${mcp.server.version}") String version, ToolRegistry tools) {
		this.document = OpenApiDocument.of(version, tools.definitions()).toString();
	}

	@GetMapping(path = "/openapi.json", produces = MediaType.APPLICATION_JSON_VALUE)
	String document() {
		return document;
	}

	@GetMapping(path = "/swagger-ui.html", produces = MediaType.TEXT_HTML_VALUE)
	Resource page() {
		return new ClassPathResource("api-docs/swagger-ui.html");
	}
}
