package de.ibikus.appa.charon.protocol;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

public class ProtocolSteps {

	private McpTestClient client;
	private McpTestClient.Reply reply;
	private CompletableFuture<McpTestClient.Reply> pending;
	private BlockingQueue<JsonNode> stream;
	private final List<String> names = new ArrayList<>();

	@Before
	public void newClient() {
		client = McpTestClient.withSession(ProtocolServer.port());
	}

	@Given("a client with a session")
	public void aClientWithASession() throws Exception {
		assertThat(client.initialize("2025-11-25").status()).isEqualTo(200);
	}

	@Given("a client of revision {string}")
	public void aClientOfRevision(String revision) {
		client = McpTestClient.modern(ProtocolServer.port(), revision);
	}

	@Given("a client with a session that can ask its user")
	public void aClientWithASessionThatCanAsk() throws Exception {
		client.capabilities = "{\"elicitation\":{\"form\":{}}}";
		aClientWithASession();
	}

	@Given("a client of revision {string} that can ask its user")
	public void aClientOfRevisionThatCanAsk(String revision) {
		aClientOfRevision(revision);
		client.capabilities = "{\"elicitation\":{}}";
	}

	@Given("the user will answer {string}")
	public void theUserWillAnswer(String action) {
		client.answer = "{\"action\":\"" + action + "\"}";
	}

	/** Without a session: the same call again, with the answer and the state of the last result. */
	@When("the client repeats {string} with the answer {string} and:")
	public void theClientRepeats(String method, String action, String params) throws Exception {
		ObjectNode repeated = (ObjectNode) McpTestClient.MAPPER.readTree(params);
		repeated.put("requestState", reply.last().at("/result/requestState").asString());
		repeated.putObject("inputResponses").putObject("approval").put("action", action);
		theClientRequestsWith(method, repeated.toString());
	}

	@Then("the client was asked {string}")
	public void theClientWasAsked(String text) {
		JsonNode request = client.isModern() ? reply.last().at("/result/inputRequests/approval")
				: reply.messages().getFirst();
		assertThat(request.get("method").asString()).isEqualTo("elicitation/create");
		assertThat(request.at("/params/message").asString()).contains(text);
	}

	@Then("the sandbox contains no {string}")
	public void theSandboxContainsNo(String path) {
		assertThat(ProtocolServer.SANDBOX.resolve(path)).doesNotExist();
	}

	@Then("the sandbox still contains {string}")
	public void theSandboxStillContains(String path) {
		assertThat(ProtocolServer.SANDBOX.resolve(path)).exists();
	}

	@Given("the client accepts only JSON")
	public void theClientAcceptsOnlyJson() {
		client.headers.put("Accept", "application/json");
	}

	@Given("the client sends the header {string} with {string}")
	public void theClientSendsTheHeader(String name, String value) {
		client.headers.put(name, value);
	}

	/** What DNS rebinding looks like: the page and the server seem to have the same origin. */
	@Given("the client sends the origin of the server itself")
	public void theClientSendsTheOriginOfTheServer() {
		client.headers.put("Origin", "http://localhost:" + ProtocolServer.port());
	}

	@Given("the client leaves out the header {string}")
	public void theClientLeavesOut(String name) {
		client.headers.put(name, null);
	}

	@When("the file {string} changes")
	@Given("the sandbox contains {string}")
	public void theSandboxContains(String path) throws Exception {
		var file = ProtocolServer.SANDBOX.resolve(path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, "content " + System.nanoTime());
	}

	@Given("the client listens for messages of the server")
	public void theClientListens() throws Exception {
		stream = client.listen();
	}

	@Given("the client listens for:")
	public void theClientListensFor(String filter) throws Exception {
		stream = client.listen(filter);
	}

	@Then("the server confirms:")
	public void theServerConfirms(String filter) throws Exception {
		JsonNode first = stream.poll(10, TimeUnit.SECONDS);
		assertThat(first.at("/params/notifications")).isEqualTo(McpTestClient.MAPPER.readTree(filter));
		assertThat(first.at("/params/_meta/io.modelcontextprotocol~1subscriptionId").asInt()).isEqualTo(99);
	}

	@When("a client initializes with version {string}")
	public void aClientInitializes(String version) throws Exception {
		client = client.isModern() ? McpTestClient.withSession(ProtocolServer.port()) : client;
		reply = client.initialize(version);
	}

	@When("the client requests {string}")
	public void theClientRequests(String method) throws Exception {
		theClientRequestsWith(method, "{}");
	}

	@When("the client requests {string} with:")
	public void theClientRequestsWith(String method, String params) throws Exception {
		reply = client.request(1, method, params);
	}

	@When("the client posts {string}")
	public void theClientPosts(String body) throws Exception {
		reply = client.post(body);
	}

	@When("the client calls the tool {string} and asks for progress")
	public void theClientCallsWithProgress(String tool) throws Exception {
		reply = client.request(1, "tools/call", callParams(tool));
	}

	@When("the client calls the tool {string} and cancels the call")
	public void theClientCancels(String tool) throws Exception {
		pending = client.requestAsync(7, "tools/call", callParams(tool));
		// The call may not have started when the first notification arrives; unknown ids are ignored
		for (int attempt = 0; attempt < 50 && !pending.isDone(); attempt++) {
			Thread.sleep(100);
			assertThat(client.post("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/cancelled\",\"params\":{\"requestId\":7}}")
					.status()).isEqualTo(202);
		}
		reply = pending.get(1, TimeUnit.SECONDS);
	}

	@When("the client calls the tool {string} and ends the session")
	public void theClientEndsTheSessionDuringACall(String tool) throws Exception {
		pending = client.requestAsync(7, "tools/call", callParams(tool));
		Thread.sleep(500);
		assertThat(client.delete().status()).isEqualTo(204);
		reply = pending.get(5, TimeUnit.SECONDS);
	}

	@When("the client calls the tool {string} and closes the connection")
	public void theClientClosesTheConnection(String tool) throws Exception {
		ProtocolServer.CANCELLED.drainPermits();
		client.requestAndDisconnect(7, "tools/call", callParams(tool));
	}

	@Then("the tool has been cancelled")
	public void theToolHasBeenCancelled() throws Exception {
		assertThat(ProtocolServer.CANCELLED.tryAcquire(10, TimeUnit.SECONDS)).isTrue();
	}

	@When("the client ends the session")
	public void theClientEndsTheSession() throws Exception {
		reply = client.delete();
	}

	@When("the client reads all pages of {string}")
	public void theClientReadsAllPages(String method) throws Exception {
		String cursor = null;
		do {
			reply = client.request(1, method, cursor == null ? "{}" : "{\"cursor\":\"" + cursor + "\"}");
			JsonNode items = reply.last().at("/result/" + method.substring(0, method.indexOf('/')));
			assertThat(items.size()).isLessThanOrEqualTo(3);
			items.forEach(item -> names.add(item.get("name").asString()));
			cursor = reply.last().at("/result/nextCursor").asString(null);
		} while (cursor != null && !cursor.isEmpty());
	}

	@When("a prompt {string} is added to the prompt directory")
	public void aPromptIsAdded(String name) throws Exception {
		Files.writeString(ProtocolServer.PROMPTS.resolve(name + ".yaml"), """
				name: %s
				inputSchema:
				  type: object
				  properties: {path: {type: string}}
				messagesTemplate:
				  - role: user
				    content: hi
				""".formatted(name));
	}

	@Then("the HTTP status is {int}")
	public void theHttpStatusIs(int status) {
		assertThat(reply.status()).as("%s", reply).isEqualTo(status);
	}

	@Then("the response is of type {string}")
	public void theResponseIsOfType(String type) {
		assertThat(reply.contentType()).startsWith(type);
	}

	@Then("the response has no messages")
	public void theResponseHasNoMessages() {
		assertThat(reply.messages()).isEmpty();
	}

	@Then("no message is a response")
	public void noMessageIsAResponse() {
		assertThat(reply.messages()).allSatisfy(message -> assertThat(message.has("method")).isTrue());
	}

	@Then("the server has assigned a session")
	public void theServerHasAssignedASession() {
		assertThat(reply.session()).matches("[\\x21-\\x7E]+");
	}

	@Then("the server has assigned no session")
	public void theServerHasAssignedNoSession() {
		assertThat(reply.session()).isNull();
	}

	@Then("the result has {string} at {string}")
	public void theResultHas(String value, String pointer) {
		assertThat(reply.last().at("/result" + pointer).asString()).as("%s", reply.last()).isEqualTo(value);
	}

	@Then("the error code is {int}")
	public void theErrorCodeIs(int code) {
		assertThat(reply.last().at("/error/code").asInt()).as("%s", reply.last()).isEqualTo(code);
	}

	@Then("the names include {string} and are unique")
	public void theNamesInclude(String name) {
		assertThat(names).contains(name).doesNotHaveDuplicates().isSorted();
	}

	@Then("the client receives these messages before the result:")
	public void theClientReceives(List<String> expected) {
		List<String> actual = reply.messages().stream().limit(reply.messages().size() - 1L)
				.map(message -> message.at("/params/message").asString("") + message.at("/params/data").asString(""))
				.toList();
		assertThat(actual).isEqualTo(expected);
	}

	/** Other notifications may come first: all clients see the changes other scenarios make. */
	@Then("the client receives the notification {string}")
	public void theClientReceivesTheNotification(String method) throws Exception {
		await(method, "");
	}

	@Then("the client learns that {string} has changed")
	public void theClientLearnsThatAResourceHasChanged(String uri) throws Exception {
		await("notifications/resources/updated", uri);
	}

	@Then("the client gets no message about {string}")
	public void theClientGetsNoMessageAbout(String uri) throws Exception {
		for (JsonNode message = stream.poll(1, TimeUnit.SECONDS); message != null; message = stream.poll(1,
				TimeUnit.SECONDS)) {
			assertThat(message.at("/params/uri").asString("")).isNotEqualTo(uri);
		}
	}

	private void await(String method, String uri) throws InterruptedException {
		long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		JsonNode message;
		do {
			message = stream.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS);
			assertThat(message).as("%s %s", method, uri).isNotNull();
		} while (!message.get("method").asString().equals(method) || !message.at("/params/uri").asString("").equals(uri));
	}

	private static String callParams(String tool) {
		return "{\"name\":\"" + tool + "\",\"arguments\":{},\"_meta\":{\"progressToken\":\"t\"}}";
	}
}
