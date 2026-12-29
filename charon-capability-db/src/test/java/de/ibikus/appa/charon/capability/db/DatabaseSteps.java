package de.ibikus.appa.charon.capability.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import de.ibikus.appa.charon.api.tool.McpTool;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the tools directly, against the demo database. */
public class DatabaseSteps {

	private static final JsonMapper MAPPER = JsonMapper.builder()
			.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

	private Database database;
	private DatabaseWriter writer;
	private Map<String, McpTool<?, ?>> tools;
	private JsonNode result;
	private DbException failure;

	@Given("the workshop database")
	public void theWorkshopDatabase() {
		TestDatabase server = TestDatabase.get();
		database = server.connect();
		writer = new DatabaseWriter(server.properties(Duration.ofSeconds(5), DataSize.ofMegabytes(1)));
		tools = Stream.<McpTool<?, ?>>of(new ListSchemasTool(database), new ListTablesTool(database),
				new DescribeTableTool(database), new QueryTool(database, 200), new ExplainTool(database),
				new SampleRowsTool(database), new SearchCatalogTool(database),
				new ExecuteTool(database, writer)).collect(Collectors.toMap(tool -> tool.descriptor().name(), Function.identity()));
	}

	@After
	public void close() {
		if (database != null) {
			database.close();
			writer.close();
		}
	}

	@When("the client calls {string} with {}")
	public void theClientCalls(String tool, String arguments) {
		call(tools.get(tool), arguments);
	}

	@When("the client queries:")
	public void theClientQueries(String sql) {
		call(tools.get("db.query"), MAPPER.writeValueAsString(Map.of("sql", sql)));
	}

	@When("the client executes:")
	public void theClientExecutes(String sql) {
		call(tools.get("db.execute"), MAPPER.writeValueAsString(Map.of("sql", sql)));
	}

	private <I, O> void call(McpTool<I, O> tool, String arguments) {
		result = null;
		failure = null;
		try {
			result = MAPPER
					.valueToTree(tool.call(MAPPER.readValue(arguments, tool.inputType()), new TestContext()).structured());
		} catch (DbException e) {
			failure = e;
		}
	}

	@When("the client reads {string}")
	public void theClientReads(String uri) {
		result = MAPPER.valueToTree(new DbResourceProvider(database).read(uri));
	}

	@When("the client gets the prompt {string} with {}")
	public void theClientGetsThePrompt(String name, String arguments) {
		Map<String, String> values = new HashMap<>();
		MAPPER.readTree(arguments).properties().forEach(entry -> values.put(entry.getKey(), entry.getValue().asString()));
		result = MAPPER.valueToTree(new DbPrompts(database).get(name, values, new TestContext()).orElseThrow());
	}

	@Then("the result has {string} at {string}")
	public void theResultHas(String value, String pointer) {
		assertThat(failure).isNull();
		assertThat(result.at(pointer).asString("")).isEqualTo(value);
	}

	@Then("the rows are {}")
	public void theRowsAre(String rows) {
		assertThat(failure).isNull();
		assertThat(result.get("rows").toString()).isEqualTo(MAPPER.readTree(rows).toString());
	}

	@Then("the result contains {string}")
	public void theResultContains(String text) {
		assertThat(failure).isNull();
		assertThat(result.toString()).contains(text);
	}

	@Then("the result does not contain {string}")
	public void theResultDoesNotContain(String text) {
		assertThat(failure).isNull();
		assertThat(result.toString()).doesNotContain(text);
	}

	@Then("the call fails with {string}")
	public void theCallFailsWith(String text) {
		assertThat(failure).isNotNull().hasMessageContaining(text);
	}
}
