package de.ibikus.appa.charon.autoconfigure;

import java.time.InstantSource;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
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
import de.ibikus.appa.charon.core.approval.ApprovalInterceptor;
import de.ibikus.appa.charon.core.handler.CompleteHandler;
import de.ibikus.appa.charon.core.handler.DiscoverHandler;
import de.ibikus.appa.charon.core.handler.InitializeHandler;
import de.ibikus.appa.charon.core.handler.ListHandler;
import de.ibikus.appa.charon.core.handler.ListenHandler;
import de.ibikus.appa.charon.core.handler.NotificationHandlers;
import de.ibikus.appa.charon.core.handler.PingHandler;
import de.ibikus.appa.charon.core.handler.PromptsGetHandler;
import de.ibikus.appa.charon.core.handler.ResourcesReadHandler;
import de.ibikus.appa.charon.core.handler.ServerDescription;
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
import de.ibikus.appa.charon.core.rpc.ServerInfo;
import de.ibikus.appa.charon.core.session.SessionRegistry;
import de.ibikus.appa.charon.core.subscription.SubscriptionRegistry;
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
	McpDispatcher mcpDispatcher(List<McpMethodHandler> handlers, ServerDescription server) {
		return new McpDispatcher(handlers,
				List.of(NotificationHandlers.initialized(), NotificationHandlers.cancelled()), server.info(),
				mapper);
	}

	@Bean
	SessionRegistry sessionRegistry(HttpTransportProperties http) {
		return new SessionRegistry(http.sessionTimeout(), http.maxSessions(), InstantSource.system());
	}

	@Bean
	SubscriptionRegistry subscriptionRegistry(HttpTransportProperties http) {
		return new SubscriptionRegistry(http.maxSessions());
	}

	/** Passes changes on to the clients: those with a session and those with a subscription. */
	@Bean
	SmartInitializingSingleton changeNotifications(PromptRegistry prompts, ResourceRegistry resources,
			SessionRegistry sessions, SubscriptionRegistry subscriptions) {
		return () -> {
			prompts.onChange(() -> {
				sessions.broadcast(JsonRpcMessages.promptsChanged());
				subscriptions.promptsChanged();
			});
			resources.onChange(new ResourceChangeListener() {
				@Override
				public void listChanged() {
					sessions.broadcast(JsonRpcMessages.resourcesChanged());
					subscriptions.resourcesChanged();
				}

				@Override
				public void updated(String canonicalUri) {
					sessions.notifySubscribers(canonicalUri, JsonRpcMessages::resourceUpdated);
					subscriptions.resourceUpdated(canonicalUri);
				}
			});
		};
	}

	/** Open streams would otherwise hold up the graceful shutdown of the web server. */
	@Bean
	ApplicationListener<ContextClosedEvent> endStreamsOnShutdown(SessionRegistry sessions,
			SubscriptionRegistry subscriptions) {
		return event -> {
			sessions.closeAll();
			subscriptions.closeAll();
		};
	}

	@Bean
	ServerDescription serverDescription(ServerProperties server, ResourceRegistry resources, PromptRegistry prompts,
			ObjectProvider<CompletionProvider> completions) {
		return ServerDescription.of(new ServerInfo(server.name(), server.title(), server.version()),
				server.instructions(), resources, prompts, completions.stream().findAny().isPresent());
	}

	@Bean
	McpMethodHandler initializeHandler(ServerDescription server) {
		return new InitializeHandler(server);
	}

	@Bean
	McpMethodHandler discoverHandler(ServerDescription server) {
		return new DiscoverHandler(server);
	}

	@Bean
	McpMethodHandler listenHandler(SubscriptionRegistry subscriptions, ResourceRegistry resources,
			PromptRegistry prompts) {
		return new ListenHandler(subscriptions, resources, prompts);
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

	/** Innermost, so that nobody is asked about a call that would be refused. */
	@Bean
	@Order(400)
	ToolInterceptor toolApproval(ToolRegistry registry, ToolPolicyProperties policy) {
		return new ApprovalInterceptor(registry, policy.approval()::requiredFor, policy.approval().timeout(),
				InstantSource.system());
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
