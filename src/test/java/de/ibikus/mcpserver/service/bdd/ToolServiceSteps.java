package de.ibikus.mcpserver.service.bdd;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.ibikus.mcpserver.config.ToolPolicyProperties;
import de.ibikus.mcpserver.dto.ToolDto;
import de.ibikus.mcpserver.service.ToolPolicyService;
import de.ibikus.mcpserver.service.ToolSchemaService;
import de.ibikus.mcpserver.service.ToolService;
import de.ibikus.mcpserver.tools.FileTool;
import de.ibikus.mcpserver.tools.ToolRiskLevel;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class ToolServiceSteps {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Set<String> allowedOnly = new HashSet<>();
    private final Map<String, JsonNode> schemasByTool = new HashMap<>();
    private final List<FileTool<?>> registryTools = new ArrayList<>();

    private ToolService toolService;

    private List<ToolDto> returnedTools;
    private Exception capturedException;

    @Given("tool policy allows only {string}")
    public void tool_policy_allows_only(String toolName) {
        allowedOnly = new HashSet<>();
        allowedOnly.add(toolName);
    }

    @Given("tool schema service returns a schema for {string}")
    public void tool_schema_service_returns_schema_for(String toolName) {
        // минимальная валидная draft-07 schema object
        JsonNode schema = objectMapper.createObjectNode()
                .put("$schema", "http://json-schema.org/draft-07/schema#")
                .put("type", "object");
        schemasByTool.put(toolName, schema);
    }

    @Given("the registry has tools {string} and {string}")
    public void the_registry_has_tools_and(String toolA, String toolB) {
        registryTools.clear();
        registryTools.add(new TestFileTool(toolA, "desc-" + toolA, false));
        registryTools.add(new TestFileTool(toolB, "desc-" + toolB, false));

        createToolService();
    }

    @Given("the registry has tools {string}")
    public void the_registry_has_tools(String toolA) {
        registryTools.clear();
        registryTools.add(new TestFileTool(toolA, "desc-" + toolA, false));
        createToolService();
    }

    @Given("there are two tools with the same name {string}")
    public void there_are_two_tools_with_same_name(String toolName) {
        registryTools.clear();
        registryTools.add(new TestFileTool(toolName, "desc-1", false));
        registryTools.add(new TestFileTool(toolName, "desc-2", false));
    }

    @When("I request tools from ToolService")
    public void i_request_tools_from_tool_service() {
        returnedTools = toolService.getTools();
    }

    @When("I request allowed tool {string}")
    public void i_request_allowed_tool(String toolName) {
        capturedException = null;
        try {
            toolService.getAllowedToolOrThrow(toolName);
        } catch (Exception e) {
            capturedException = e;
        }
    }

    @When("I create ToolService with duplicate tools")
    public void i_create_tool_service_with_duplicate_tools() {
        capturedException = null;
        try {
            createToolService();
        } catch (Exception e) {
            capturedException = e;
        }
    }

    @Then("I should get {int} tool")
    public void i_should_get_tools(int expectedCount) {
        assertNotNull(returnedTools);
        assertEquals(expectedCount, returnedTools.size());
    }

    @Then("the returned tool names should be:")
    public void the_returned_tool_names_should_be(DataTable table) {
        List<String> expected = table.asList();
        List<String> actual = returnedTools.stream().map(ToolDto::getName).toList();
        assertEquals(expected, actual);
    }

    @Then("each returned tool should have input schema")
    public void each_returned_tool_should_have_input_schema() {
        for (ToolDto dto : returnedTools) {
            assertNotNull(dto.getInputSchema(), "inputSchema must not be null for tool " + dto.getName());
        }
    }

    @Then("an IllegalArgumentException should be thrown with message containing {string}")
    public void illegal_argument_should_be_thrown(String fragment) {
        assertNotNull(capturedException, "Expected exception, but none was thrown");
        assertTrue(capturedException instanceof IllegalArgumentException,
                "Expected IllegalArgumentException but got: " + capturedException.getClass());
        assertTrue(capturedException.getMessage().contains(fragment),
                "Expected message containing '" + fragment + "' but got: " + capturedException.getMessage());
    }

    @Then("an IllegalStateException should be thrown with message containing {string}")
    public void illegal_state_should_be_thrown(String fragment) {
        assertNotNull(capturedException, "Expected exception, but none was thrown");
        assertTrue(capturedException instanceof IllegalStateException,
                "Expected IllegalStateException but got: " + capturedException.getClass());
        assertTrue(capturedException.getMessage().contains(fragment),
                "Expected message containing '" + fragment + "' but got: " + capturedException.getMessage());
    }

    private void createToolService() {
    	Set<String> allowed = Set.of("fs.read_file");

    	FakeToolPolicyService policy = new FakeToolPolicyService(allowed);
        ToolSchemaService schemaService = new FakeToolSchemaService(schemasByTool);

        toolService = new ToolService(registryTools, policy, schemaService);
    }

    /**
     * Minimal test tool implementation.
     */
    private static final class TestFileTool implements FileTool<Object> {
        private final String name;
        private final String description;
        private final boolean readOnly;

        private TestFileTool(String name, String description, boolean readOnly) {
            this.name = name;
            this.description = description;
            this.readOnly = readOnly;
        }

        @Override public String getName() { return name; }
        @Override public String getDescription() { return description; }
        @Override public boolean isReadOnly() { return readOnly; }

        @Override
        public Object execute(Object input) {
            throw new UnsupportedOperationException("Not needed for ToolService tests");
        }
        
        @Override
        public Class<Object> getInputType() {
            return Object.class;
        }

		@Override
		public ToolRiskLevel getRiskLevel() {
			// TODO Auto-generated method stub
			return null;
		}
    }

    /**
     * Fake policy: allow only listed tools.
     */
    static final class FakeToolPolicyService extends ToolPolicyService {

        private final Set<String> allowedOnly;

        FakeToolPolicyService(Set<String> allowedOnly) {
            super(new ToolPolicyProperties()); // пустые props
            this.allowedOnly = allowedOnly;
        }

        @Override
        public boolean isAllowed(String toolName) {
            return allowedOnly.contains(toolName);
        }
    }


    /**
     * Fake schema service: returns predefined JsonNode.
     */
    private static final class FakeToolSchemaService extends ToolSchemaService {
        private final Map<String, JsonNode> schemas;

        FakeToolSchemaService(Map<String, JsonNode> schemas) {
            // если твой ToolSchemaService требует SchemaLoader в конструкторе —
            // тогда лучше не наследоваться, а сделать интерфейс.
            // Здесь — минимально, под текущий контракт.
            super(null);
            this.schemas = schemas;
        }

        @Override
        public JsonNode getInputSchemaOrThrow(String toolName) {
            JsonNode node = schemas.get(toolName);
            if (node == null) {
                throw new IllegalArgumentException("Schema not found for tool: " + toolName);
            }
            return node;
        }
    }
}