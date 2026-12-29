package de.ibikus.appa.charon.apidocs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.schema.JsonSchemas;
import de.ibikus.appa.charon.testsupport.HttpContract;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The contract is valid OpenAPI and complete, and the server with login keeps to it. */
@SpringBootTest(properties = { "charon.api-docs.enabled=true", "mcp.auth.mode=oauth", "mcp.tools.allowed=" })
@AutoConfigureMockMvc
class ApiDocsTest {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();
	/** Pages for people. */
	private static final Set<String> PAGES = Set.of("/oauth2/consent", "/openapi.json", "/swagger-ui.html");

	@TempDir
	private static Path directory;

	@Autowired
	private MockMvc mvc;
	@Autowired
	private List<McpMethodHandler> handlers;
	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("mcp.prompts.dir", directory::toString);
		registry.add("mcp.auth.oauth.key-file", () -> directory.resolve("jwt.json").toString());
		registry.add("charon.capabilities.fs.roots.sandbox.path", directory::toString);
	}

	private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request).andReturn().getResponse();
	}

	private static void assertValid(JsonNode document) throws Exception {
		try (InputStream in = ApiDocsTest.class.getResourceAsStream("/openapi-schema/3.1-2022-10-07.json")) {
			assertThat(JsonSchemas.violations(JsonSchemas.compile(MAPPER.readTree(in)), document)).isEmpty();
		}
		document.findValues("$ref").stream().map(JsonNode::asString).distinct()
				.forEach(ref -> assertThat(document.at(ref.substring(1)).isMissingNode()).as(ref).isFalse());
	}

	@Test
	void theContractIsValid() throws Exception {
		assertValid(HttpContract.DOCUMENT);
		List<String> ids = HttpContract.DOCUMENT.path("paths").findValues("operationId").stream().map(JsonNode::asString)
				.toList();
		assertThat(ids).doesNotHaveDuplicates().hasSizeGreaterThan(10);
	}

	@Test
	void theContractHasAllMethods() {
		Set<String> documented = new TreeSet<>();
		for (JsonNode reference : HttpContract.DOCUMENT.at("/components/schemas/Request/oneOf")) {
			JsonNode method = HttpContract.DOCUMENT.at(reference.get("$ref").asString().substring(1)).at("/properties/method");
			if (method.has("const")) {
				documented.add(method.get("const").asString());
			}
			method.path("enum").forEach(name -> documented.add(name.asString()));
		}
		assertThat(documented).isEqualTo(handlers.stream().map(McpMethodHandler::method)
				.filter(method -> !method.startsWith("notifications/")).collect(Collectors.toCollection(TreeSet::new)));
	}

	@Test
	void theContractHasAllEndpoints() {
		mappings.getHandlerMethods().forEach((mapping, method) -> {
			if (method.getBeanType().getName().startsWith("de.ibikus")) {
				mapping.getPatternValues().stream().filter(path -> !PAGES.contains(path))
						.forEach(path -> mapping.getMethodsCondition().getMethods().forEach(verb -> assertThat(
								HttpContract.DOCUMENT.path("paths").path(path).has(verb.name().toLowerCase())).as("%s %s", verb, path)
								.isTrue()));
			}
		});
	}

	@Test
	void theDocumentOfTheServerDescribesItsTools() throws Exception {
		JsonNode document = MAPPER.readTree(call(get("/openapi.json")).getContentAsString());
		assertValid(document);
		assertThat(document.at("/info/version").asString()).matches("\\d+\\.\\d+\\.\\d+.*");
		JsonNode schemas = document.at("/components/schemas");
		assertThat(schemas.at("/fs.read.arguments/properties/path/type").asString()).isEqualTo("string");
		assertThat(schemas.has("fs.read.result")).isTrue();
	}

	@Test
	void thePageAndItsFilesAreThere() throws Exception {
		String page = call(get("/swagger-ui.html")).getContentAsString();
		assertThat(page).contains("swagger-ui/charon.js");
		for (String file : List.of("charon.js", "swagger-ui-bundle.js", "swagger-ui.css", "favicon-32x32.png")) {
			assertThat(call(get("/swagger-ui/" + file)).getStatus()).as(file).isEqualTo(200);
		}
	}

	@Test
	void otherEndpointsKeepToTheContract() throws Exception {
		for (String path : List.of("/.well-known/oauth-protected-resource", "/.well-known/oauth-protected-resource/mcp",
				"/.well-known/oauth-authorization-server", "/.well-known/openid-configuration", "/oauth2/jwks")) {
			check("GET", path, call(get(path)), 200);
		}
		check("POST", "/mcp", call(post("/mcp").contentType(MediaType.APPLICATION_JSON).content("{}")), 401);
		check("GET", "/mcp", call(get("/mcp")), 401);
		check("DELETE", "/mcp", call(delete("/mcp")), 401);
	}

	private static void check(String method, String path, MockHttpServletResponse response, int status) throws Exception {
		assertThat(response.getStatus()).as(path).isEqualTo(status);
		String body = response.getContentAsString();
		HttpContract.checkResponse(method, path, status, response.getContentType(), List.copyOf(response.getHeaderNames()),
				body.isEmpty() ? List.of() : List.of(MAPPER.readTree(body)));
	}
}
