package de.ibikus.appa.charon.autoconfigure;

import java.time.InstantSource;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.annotation.Order;

import de.ibikus.appa.charon.api.caller.Caller;
import de.ibikus.appa.charon.api.completion.CompletionProvider;
import de.ibikus.appa.charon.api.prompt.PromptProvider;
import de.ibikus.appa.charon.api.resource.ResourceChangeListener;
import de.ibikus.appa.charon.api.resource.ResourceProvider;
import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.core.handler.CompleteHandler;
import de.ibikus.appa.charon.core.handler.InitializeHandler;
import de.ibikus.appa.charon.core.handler.ListHandler;
import de.ibikus.appa.charon.core.handler.NotificationHandlers;
import de.ibikus.appa.charon.core.handler.PingHandler;
import de.ibikus.appa.charon.core.handler.PromptsGetHandler;
import de.ibikus.appa.charon.core.handler.ResourcesReadHandler;
import de.ibikus.appa.charon.core.handler.SetLevelHandler;
import de.ibikus.appa.charon.core.handler.SubscriptionHandler;
import de.ibikus.appa.charon.core.handler.ToolsCallHandler;
import de.ibikus.appa.charon.core.page.Paginator;
import de.ibikus.appa.charon.core.prompt.PromptRegistry;
import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.rpc.JsonRpcMessages;
import de.ibikus.appa.charon.core.rpc.McpDispatcher;
import de.ibikus.appa.charon.core.rpc.McpMethodHandler;
import de.ibikus.appa.charon.core.schema.JsonSchemaGenerator;
import de.ibikus.appa.charon.core.session.SessionRegistry;
import de.ibikus.appa.charon.core.tool.AuditInterceptor;
import de.ibikus.appa.charon.core.tool.ScopeInterceptor;
import de.ibikus.appa.charon.core.tool.ToolInterceptor;
import de.ibikus.appa.charon.core.tool.ToolInvoker;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import de.ibikus.appa.charon.transport.http.CallerResolver;
import de.ibikus.appa.charon.transport.http.HttpTransportProperties;
import de.ibikus.appa.charon.transport.http.McpHttpController;
import io.micrometer.observation.ObservationRegistry;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds the MCP server from the beans of the application: every bean that implements an SPI interface is
 * registered, every {@link McpMethodHandler} bean becomes a protocol method, every {@link ToolInterceptor} bean
 * wraps the tool calls.
 */
@AutoConfiguration(afterName = "org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableConfigurationProperties({ ServerProperties.class, ToolPolicyProperties.class, HttpTransportProperties.class })
public class CharonMcpAutoConfiguration {

	/** The engine's own mapper: the wire format must not depend on the {@code spring.jackson} settings. */
	private final JsonMapper mapper = JsonMapper.builder().build();

	@Bean
	ToolRegistry toolRegistry(ObjectProvider<McpTool<?, ?>> tools, ToolPolicyProperties policy) {
		return new ToolRegistry(tools.orderedStream().toList(), policy::permits, new JsonSchemaGenerator());
	}

	@Bean
	ResourceRegistry resourceRegistry(ObjectProvider<ResourceProvider> providers) {
		return new ResourceRegistry(providers.orderedStream().toList());
	}

	@Bean
	PromptRegistry promptRegistry(ObjectProvider<PromptProvider> providers) {
		return new PromptRegistry(providers.orderedStream().toList());
	}

	@Bean
	Paginator paginator(ServerProperties server) {
		return new Paginator(server.pageSize());
	}

	@Bean
	McpDispatcher mcpDispatcher(List<McpMethodHandler> handlers) {
		return new McpDispatcher(handlers,
				List.of(NotificationHandlers.initialized(), NotificationHandlers.cancelled()), mapper);
	}

	@Bean
	SessionRegistry sessionRegistry(HttpTransportProperties http, PromptRegistry prompts, ResourceRegistry resources) {
		SessionRegistry sessions = new SessionRegistry(http.sessionTimeout(), http.maxSessions(), InstantSource.system());
		prompts.onChange(() -> sessions
				.broadcast(JsonRpcMessages.notification("notifications/prompts/list_changed", null)));
		resources.onChange(new ResourceChangeListener() {
			@Override
			public void listChanged() {
				sessions.broadcast(JsonRpcMessages.notification("notifications/resources/list_changed", null));
			}

			@Override
			public void updated(String canonicalUri) {
				sessions.notifySubscribers(canonicalUri, JsonRpcMessages::resourceUpdated);
			}
		});
		return sessions;
	}

	/** Open streams would otherwise hold up the graceful shutdown of the web server. */
	@Bean
	ApplicationListener<ContextClosedEvent> endSessionsOnShutdown(SessionRegistry sessions) {
		return event -> sessions.closeAll();
	}

	@Bean
	McpMethodHandler initializeHandler(ServerProperties server, ResourceRegistry resources, PromptRegistry prompts,
			ObjectProvider<CompletionProvider> completions) {
		return new InitializeHandler(
				new InitializeHandler.ServerInfo(server.name(), server.title(), server.version()),
				server.instructions(), resources, prompts, completions.stream().findAny().isPresent());
	}

	@Bean
	McpMethodHandler setLevelHandler() {
		return new SetLevelHandler();
	}

	@Bean
	McpMethodHandler completeHandler(ObjectProvider<CompletionProvider> providers, PromptRegistry prompts,
			ResourceRegistry resources) {
		return new CompleteHandler(providers.orderedStream().toList(), prompts, resources);
	}

	@Bean
	McpMethodHandler pingHandler() {
		return new PingHandler();
	}

	@Bean
	McpMethodHandler toolsListHandler(ToolRegistry registry, Paginator paginator) {
		return ListHandler.tools(registry, paginator);
	}

	@Bean
	McpMethodHandler toolsCallHandler(ToolRegistry registry, ObjectProvider<ToolInterceptor> interceptors) {
		return new ToolsCallHandler(new ToolInvoker(registry, mapper, interceptors.orderedStream().toList()));
	}

	/** Observation and audit surround the scope check, so that refused calls are visible too. */
	@Bean
	@Order(100)
	@ConditionalOnBean(ObservationRegistry.class)
	ToolInterceptor toolObservation(ObservationRegistry observations) {
		return new ObservationInterceptor(observations);
	}

	@Bean
	@Order(200)
	ToolInterceptor toolAudit() {
		return new AuditInterceptor();
	}

	@Bean
	@Order(300)
	ToolInterceptor toolScopes() {
		return new ScopeInterceptor();
	}

	/** Without the security module every caller may do everything. */
	@Bean
	@ConditionalOnMissingBean
	McpHttpController mcpHttpController(McpDispatcher dispatcher, SessionRegistry sessions,
			HttpTransportProperties http, ObjectProvider<CallerResolver> callers) {
		return new McpHttpController(dispatcher, sessions, http,
				callers.getIfAvailable(() -> request -> Caller.UNRESTRICTED));
	}

	@Bean
	McpMethodHandler resourcesListHandler(ResourceRegistry registry, Paginator paginator) {
		return ListHandler.resources(registry, paginator);
	}

	@Bean
	McpMethodHandler resourceTemplatesListHandler(ResourceRegistry registry, Paginator paginator) {
		return ListHandler.resourceTemplates(registry, paginator);
	}

	@Bean
	McpMethodHandler resourcesReadHandler(ResourceRegistry registry) {
		return new ResourcesReadHandler(registry);
	}

	@Bean
	McpMethodHandler subscribeHandler(ResourceRegistry registry) {
		return SubscriptionHandler.subscribe(registry);
	}

	@Bean
	McpMethodHandler unsubscribeHandler(ResourceRegistry registry) {
		return SubscriptionHandler.unsubscribe(registry);
	}

	@Bean
	McpMethodHandler promptsListHandler(PromptRegistry registry, Paginator paginator) {
		return ListHandler.prompts(registry, paginator);
	}

	@Bean
	McpMethodHandler promptsGetHandler(PromptRegistry registry) {
		return new PromptsGetHandler(registry);
	}
}
