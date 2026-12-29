package de.ibikus.appa.charon.tool.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.List;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import de.ibikus.appa.charon.core.tool.ToolDefinition;
import de.ibikus.appa.charon.core.tool.ToolInvoker;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.json.JsonMapper;

public class ToolServiceSteps {

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	private String allowed;
	private List<TestTool> tools;
	private List<ToolDefinition> listed;
	private Throwable failure;

	@Given("tool policy allows only {string}")
	public void toolPolicyAllowsOnly(String name) {
		allowed = name;
	}

	@Given("the capabilities provide the tools {string} and {string}")
	public void theCapabilitiesProvide(String first, String second) {
		tools = Stream.of(first, second).map(TestTool::new).toList();
	}

	@When("the client lists the tools")
	public void theClientListsTheTools() {
		listed = registry().definitions();
	}

	@When("the client calls the tool {string}")
	public void theClientCallsTheTool(String name) {
		ToolInvoker invoker = new ToolInvoker(registry(), MAPPER, List.of());
		failure = catchThrowable(() -> invoker.invoke(name, MAPPER.createObjectNode(), RequestContext.anonymous()));
	}

	@When("the server starts")
	public void theServerStarts() {
		failure = catchThrowable(this::registry);
	}

	@Then("it sees exactly these tools:")
	public void itSeesExactly(DataTable names) {
		assertThat(listed).extracting(ToolDefinition::name).containsExactlyElementsOf(names.asList());
	}

	@Then("each listed tool has an input schema")
	public void eachListedToolHasAnInputSchema() {
		assertThat(listed).allSatisfy(tool -> assertThat(tool.inputSchema().at("/type").asString()).isEqualTo("object"));
	}

	@Then("the call is rejected with code {int} and a message containing {string}")
	public void theCallIsRejected(int code, String fragment) {
		assertThat(failure).hasMessageContaining(fragment).isInstanceOfSatisfying(McpException.class,
				e -> assertThat(e.code()).isEqualTo(code));
	}

	@Then("the start fails with a message containing {string}")
	public void theStartFails(String fragment) {
		assertThat(failure).isInstanceOf(IllegalStateException.class).hasMessageContaining(fragment);
	}

	private ToolRegistry registry() {
		return new ToolRegistry(tools, name -> name.equals(allowed), new JsonSchemaGenerator());
	}

	record NoInput() {
	}

	private record TestTool(String name) implements McpTool<NoInput, Void> {

		@Override
		public ToolDescriptor descriptor() {
			return new ToolDescriptor(name, name, "Test tool " + name, RiskLevel.READ);
		}

		@Override
		public Class<NoInput> inputType() {
			return NoInput.class;
		}

		@Override
		public Class<Void> outputType() {
			return Void.class;
		}

		@Override
		public ToolResult<Void> call(NoInput input, ToolContext context) {
			return ToolResult.text("called");
		}
	}
}
