package de.ibikus.appa.charon.security;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import de.ibikus.appa.charon.transport.http.CallerResolver;
import de.ibikus.appa.charon.transport.http.HttpTransportProperties;

/** Protects {@code /mcp} in all modes. The mode is decided in one place, so that no mode can be left without a rule. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ McpAuthProperties.class, HttpTransportProperties.class })
public class McpSecurityConfiguration {

	/** Must come before every chain without a matcher, such as the catch-all chain of the application. */
	@Bean
	@Order(10)
	SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http, McpAuthProperties auth,
			HttpTransportProperties transport, ObjectProvider<McpTokenDecoder> tokens) throws Exception {
		http.securityMatcher("/mcp", "/mcp/**").cors(cors -> cors.configurationSource(cors(transport)))
				// No cookies: a foreign page cannot act for the user
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
		switch (auth.mode()) {
		case NONE -> http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll());
		case API_KEY -> http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
				.addFilterBefore(new ApiKeyAuthenticationFilter(auth), AnonymousAuthenticationFilter.class)
				.exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, e) -> {
					response.setHeader("WWW-Authenticate", "Bearer");
					response.setStatus(HttpStatus.UNAUTHORIZED.value());
				}));
		case OAUTH -> {
			BearerTokenAuthenticationEntryPoint entryPoint = new BearerTokenAuthenticationEntryPoint();
			entryPoint.setResourceMetadataParameterResolver(request -> ProtectedResourceMetadata.url(transport));
			http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
					.oauth2ResourceServer(server -> server.authenticationEntryPoint(entryPoint)
							.jwt(jwt -> jwt.decoder(tokens.getObject().decoder())));
		}
		}
		return http.build();
	}

	@Bean
	@ConditionalOnMissingBean
	CallerResolver callerResolver(McpAuthProperties auth, HttpTransportProperties transport) {
		return new SecurityCallerResolver(auth.mode(), transport);
	}

	static CorsConfigurationSource cors(HttpTransportProperties http) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(List.copyOf(http.allowedOrigins()));
		cors.addAllowedMethod("*");
		cors.addAllowedHeader("*");
		// Browser clients must be able to read the session id of the initialize response and the challenge
		cors.setExposedHeaders(List.of("Mcp-Session-Id", "WWW-Authenticate"));
		cors.setAllowCredentials(true);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}
}
