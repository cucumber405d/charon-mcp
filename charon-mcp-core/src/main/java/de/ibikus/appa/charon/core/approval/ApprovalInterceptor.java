package de.ibikus.appa.charon.core.approval;

import java.security.Principal;
import java.time.Duration;
import java.time.InstantSource;
import java.util.Map;
import java.util.function.Predicate;

import de.ibikus.appa.charon.api.error.McpException;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.core.rpc.ClientInput;
import de.ibikus.appa.charon.core.rpc.Era;
import de.ibikus.appa.charon.core.rpc.RequestContext;
import de.ibikus.appa.charon.core.tool.CallToolResult;
import de.ibikus.appa.charon.core.tool.InputRequired;
import de.ibikus.appa.charon.core.tool.ToolCall;
import de.ibikus.appa.charon.core.tool.ToolInterceptor;
import de.ibikus.appa.charon.core.tool.ToolOutcome;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Runs a risky tool only after the person at the client has agreed to this very call. The question is an elicitation
 * without fields: in the legacy era a request to the client while the call waits, in the modern era a result after
 * which the client repeats the call.
 * <p>
 * The answer comes from the client. So this protects against mistakes of the model, not against a client that agrees
 * without asking; what a caller may do at all is decided by the scopes. Every answer is written to the logger
 * {@code charon.audit}.
 */
public final class ApprovalInterceptor implements ToolInterceptor {

	private static final Logger audit = LoggerFactory.getLogger("charon.audit");
	private static final String ELICITATION = "elicitation";
	private static final String METHOD = "elicitation/create";
	/** Name of the question in the modern era. */
	private static final String QUESTION = "approval";

	private final ToolRegistry registry;
	private final Predicate<ToolDescriptor> required;
	private final Duration timeout;
	private final PendingApprovals pending;

	/**
	 * @param required which tools need approval
	 * @param timeout  how long the person may think about it
	 */
	public ApprovalInterceptor(ToolRegistry registry, Predicate<ToolDescriptor> required, Duration timeout,
			InstantSource clock) {
		this.registry = registry;
		this.required = required;
		this.timeout = timeout;
		this.pending = new PendingApprovals(timeout, clock);
	}

	@Override
	public ToolOutcome intercept(ToolCall call, Chain chain) {
		// Nobody should be asked about a call that will fail anyway
		if (!required.test(call.tool()) || !registry.accepts(call.tool().name(), call.arguments())) {
			return chain.proceed(call);
		}
		if (!(call.context() instanceof RequestContext context)) {
			throw new IllegalStateException("No way to ask for approval");
		}
		return context.era() == Era.MODERN ? withoutSession(call, chain, context) : withSession(call, chain, context);
	}

	private ToolOutcome withSession(ToolCall call, Chain chain, RequestContext context) {
		if (!canBeAsked(context) || !context.reachesClient()) {
			audit(call, "impossible");
			return CallToolResult.error("Tool '" + call.tool().name() + "' was not run: a person must approve it, but this "
					+ "client cannot ask (it does not support elicitation)");
		}
		return decide(call, chain, context.ask(METHOD, question(call), timeout).orElse(null));
	}

	private ToolOutcome withoutSession(ToolCall call, Chain chain, RequestContext context) {
		String caller = context.principal().map(Principal::getName).orElse(null);
		ClientInput input = context.input().orElse(null);
		if (input != null && input.requestState() != null) {
			if (!pending.take(input.requestState(), caller, call.tool().name(), call.arguments())) {
				audit(call, "invalid");
				throw McpException.invalidParams("requestState is unknown, has expired or was used before, or belongs to "
						+ "another call; repeat the call without it");
			}
			JsonNode answer = input.responses().get(QUESTION);
			if (answer != null) {
				return decide(call, chain, answer);
			}
		}
		if (!canBeAsked(context)) {
			audit(call, "impossible");
			throw new McpException(McpException.MISSING_CLIENT_CAPABILITY,
					"A person must approve this call, but the client does not support elicitation",
					Map.of("requiredCapabilities", Map.of(ELICITATION, Map.of("form", Map.of()))));
		}
		ObjectNode request = JsonNodeFactory.instance.objectNode().put("method", METHOD);
		request.set("params", question(call));
		return new InputRequired(Map.of(QUESTION, request),
				pending.add(caller, call.tool().name(), call.arguments()));
	}

	/** @param answer an {@code ElicitResult}, {@code null} if there is none */
	private ToolOutcome decide(ToolCall call, Chain chain, JsonNode answer) {
		String action = answer == null ? "none" : answer.path("action").asString("");
		switch (action) {
		case "accept" -> {
			audit(call, "accept");
			return chain.proceed(call);
		}
		case "decline", "cancel", "none" -> audit(call, action);
		default -> audit(call, "invalid");
		}
		return CallToolResult.error("Tool '" + call.tool().name() + "' was not run: "
				+ (action.equals("decline") ? "the user has declined it" : "the user has not approved it"));
	}

	/** An empty declaration means that the client can show forms. */
	private static boolean canBeAsked(RequestContext context) {
		JsonNode declared = context.clientCapabilities().path(ELICITATION);
		return declared.isObject() && (declared.isEmpty() || declared.has("form"));
	}

	private static ObjectNode question(ToolCall call) {
		ObjectNode params = JsonNodeFactory.instance.objectNode().put("message", ApprovalMessage.of(call));
		params.putObject("requestedSchema").put("type", "object").putObject("properties");
		return params;
	}

	private static void audit(ToolCall call, String answer) {
		audit.info("approval tool={} caller={} answer={}", call.tool().name(),
				call.context().principal().map(Principal::getName).orElse("-"), answer);
	}
}
