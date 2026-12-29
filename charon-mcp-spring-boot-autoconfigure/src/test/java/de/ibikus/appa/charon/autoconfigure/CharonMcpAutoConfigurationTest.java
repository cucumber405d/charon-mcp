package de.ibikus.appa.charon.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.FilterChainProxy;

import de.ibikus.appa.charon.api.tool.McpTool;
import de.ibikus.appa.charon.api.tool.RiskLevel;
import de.ibikus.appa.charon.api.tool.ToolContext;
import de.ibikus.appa.charon.api.tool.ToolDescriptor;
import de.ibikus.appa.charon.api.tool.ToolResult;
import de.ibikus.appa.charon.core.tool.ToolDefinition;
import de.ibikus.appa.charon.core.tool.ToolInterceptor;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import de.ibikus.appa.charon.security.McpScopes;
import de.ibikus.appa.charon.security.McpSecurityConfiguration;
import de.ibikus.appa.charon.security.ProtectedResourceMetadata;
import de.ibikus.appa.charon.transport.http.CallerResolver;
import de.ibikus.appa.charon.transport.http.McpHttpController;

/** An application of somebody else: one tool bean and the starter. */
class CharonMcpAutoConfigurationTest {

	private final AutoConfigurations autoConfigurations = AutoConfigurations.of(CharonMcpAutoConfiguration.class,
			CharonMcpSecurityAutoConfiguration.class, SecurityAutoConfiguration.class,
			ServletWebSecurityAutoConfiguration.class, WebMvcAutoConfiguration.class);
	private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
			.withConfiguration(autoConfigurations).withUserConfiguration(OneTool.class);

	@TempDir
	private Path directory;

	@Configuration(proxyBeanMethods = false)
	static class OneTool {

		record Input() {
		}

		@Bean
		McpTool<Input, Void> greet() {
			return new McpTool<>() {
				@Override
				public ToolDescriptor descriptor() {
					return new ToolDescriptor("demo.greet", "Greet", "Greets.", RiskLevel.READ).requiring("demo:use");
				}

				@Override
				public Class<Input> inputType() {
					return Input.class;
				}

				@Override
				public Class<Void> outputType() {
					return Void.class;
				}

				@Override
				public ToolResult<Void> call(Input input, ToolContext context) {
					return ToolResult.text("hello");
				}
			};
		}
	}

	@Test
	void aToolBeanIsEnoughForAServer() {
		runner.run(context -> {
			assertThat(context).hasNotFailed().hasSingleBean(McpHttpController.class);
			assertThat(context.getBean(ToolRegistry.class).definitions()).extracting(ToolDefinition::name)
					.containsExactly("demo.greet");
			assertThat(context.getBean(McpScopes.class).all()).containsExactly("demo:use", "mcp");
			assertThat(context.getBeansOfType(ToolInterceptor.class)).containsOnlyKeys("toolAudit", "toolScopes",
					"toolApproval");
			assertThat(context).doesNotHaveBean(ProtectedResourceMetadata.class);
		});
	}

	@Test
	void destructiveToolsNeedApprovalUnlessConfiguredOtherwise() {
		var demo = new ToolDescriptor("demo.greet", "Greet", "Greets.", RiskLevel.READ);
		var delete = new ToolDescriptor("demo.delete", "Delete", "Deletes.", RiskLevel.DESTRUCTIVE);
		runner.run(context -> {
			var approval = context.getBean(ToolPolicyProperties.class).approval();
			assertThat(approval.requiredFor(demo)).isFalse();
			assertThat(approval.requiredFor(delete)).isTrue();
		});
		runner.withPropertyValues("mcp.tools.approval.risks=", "mcp.tools.approval.tools=demo.greet").run(context -> {
			var approval = context.getBean(ToolPolicyProperties.class).approval();
			assertThat(approval.requiredFor(demo)).isTrue();
			assertThat(approval.requiredFor(delete)).isFalse();
			assertThat(approval.requiredFor(delete.withApproval())).isTrue();
		});
	}

	@Test
	void theDefaultModeGrantsEveryScope() {
		runner.run(context -> assertThat(
				context.getBean(CallerResolver.class).resolve(new MockHttpServletRequest()).hasScope("any")).isTrue());
	}

	@Test
	void withAuthenticationAnUnknownCallerHasNoScope() {
		runner.withPropertyValues("mcp.auth.mode=api-key", "mcp.auth.api-key=k").run(context -> assertThat(
				context.getBean(CallerResolver.class).resolve(new MockHttpServletRequest()).hasScope("any")).isFalse());
	}

	@Test
	void oauthModeAddsTheAuthorizationServer() {
		runner.withPropertyValues("mcp.auth.mode=oauth", "mcp.auth.oauth.key-file=" + directory.resolve("key.json"))
				.run(context -> {
					assertThat(context).hasNotFailed().hasSingleBean(ProtectedResourceMetadata.class)
							.hasSingleBean(UserDetailsService.class);
					assertThat(context.getBean(FilterChainProxy.class).getFilterChains()).hasSizeGreaterThanOrEqualTo(3);
				});
	}

	@Test
	void anUnknownModeOrAPublicUrlWithPathStopsTheStart() {
		runner.withPropertyValues("mcp.auth.mode=oath").run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("mcp.http.public-url=https://example.org/charon")
				.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void theSecurityModuleIsOptional() {
		new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(CharonMcpAutoConfiguration.class,
				CharonMcpSecurityAutoConfiguration.class)).withUserConfiguration(OneTool.class)
				.withClassLoader(new FilteredClassLoader(McpSecurityConfiguration.class))
				.run(context -> assertThat(context).hasNotFailed().hasSingleBean(McpHttpController.class)
						.doesNotHaveBean(CallerResolver.class));
	}

	@Test
	void outsideAWebApplicationNothingIsConfigured() {
		new ApplicationContextRunner().withConfiguration(autoConfigurations)
				.run(context -> assertThat(context).doesNotHaveBean(ToolRegistry.class));
	}
}
