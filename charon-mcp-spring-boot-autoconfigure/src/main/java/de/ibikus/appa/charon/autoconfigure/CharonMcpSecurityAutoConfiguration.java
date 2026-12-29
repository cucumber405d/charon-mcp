package de.ibikus.appa.charon.autoconfigure;

import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import de.ibikus.appa.charon.core.resource.ResourceRegistry;
import de.ibikus.appa.charon.core.tool.ToolRegistry;
import de.ibikus.appa.charon.security.AuthorizationServerConfiguration;
import de.ibikus.appa.charon.security.McpScopes;
import de.ibikus.appa.charon.security.McpSecurityConfiguration;

/** Protects {@code /mcp} according to {@code mcp.auth.mode} if the security module is present. */
@AutoConfiguration(after = CharonMcpAutoConfiguration.class, beforeName = {
		"org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
		"org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
		"org.springframework.boot.security.oauth2.server.authorization.autoconfigure.servlet.OAuth2AuthorizationServerAutoConfiguration",
		"org.springframework.boot.security.oauth2.server.authorization.autoconfigure.servlet.OAuth2AuthorizationServerJwtAutoConfiguration" })
@ConditionalOnClass(McpSecurityConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Import({ McpSecurityConfiguration.class, AuthorizationServerConfiguration.class })
public class CharonMcpSecurityAutoConfiguration {

	@Bean
	McpScopes mcpScopes(ToolRegistry tools, ResourceRegistry resources) {
		return McpScopes.of(Stream.concat(tools.scopes().stream(), resources.scopes().stream())
				.collect(Collectors.toSet()));
	}
}
