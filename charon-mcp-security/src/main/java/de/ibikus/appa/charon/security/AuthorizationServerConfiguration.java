package de.ibikus.appa.charon.security;

import java.time.InstantSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import de.ibikus.appa.charon.transport.http.HttpTransportProperties;

/**
 * The built-in OAuth 2.1 authorization server: login page, consent and tokens for {@code /mcp}. Exists only with
 * {@code mcp.auth.mode=oauth}; in the other modes the server has no login and no OAuth endpoints.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mcp.auth.mode", havingValue = "oauth")
@EnableConfigurationProperties(SecurityUsersProperties.class)
public class AuthorizationServerConfiguration {

	@Bean
	@Order(1)
	SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http, HttpTransportProperties transport,
			McpAuthProperties auth) throws Exception {
		AuthorizationResponses responses = new AuthorizationResponses(transport.baseUrl());
		Map<String, Object> abilities = Map.of("authorization_response_iss_parameter_supported", true,
				"client_id_metadata_document_supported", !auth.oauth().trustedClientHosts().isEmpty());
		OAuth2AuthorizationServerConfigurer server = new OAuth2AuthorizationServerConfigurer();
		return http.securityMatcher(server.getEndpointsMatcher())
				.with(server, configurer -> configurer
						.authorizationEndpoint(endpoint -> endpoint.authorizationResponseHandler(responses)
								.errorResponseHandler(responses).consentPage(ConsentPage.PATH)
								.authorizationCodeRequestAuthenticationValidator(new RedirectUris()))
						.authorizationServerMetadataEndpoint(endpoint -> endpoint.authorizationServerMetadataCustomizer(
								metadata -> metadata.claims(claims -> claims.putAll(abilities))))
						.oidc(oidc -> oidc.providerConfigurationEndpoint(endpoint -> endpoint.providerConfigurationCustomizer(
								metadata -> metadata.claims(claims -> claims.putAll(abilities))))))
				.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
				.cors(cors -> cors.configurationSource(McpSecurityConfiguration.cors(transport)))
				.csrf(AbstractHttpConfigurer::disable)
				// Not 401, but the login page
				.exceptionHandling(errors -> errors
						.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")))
				.build();
	}

	/** The login page and the metadata that clients read before they have a token. */
	@Bean
	@Order(2)
	SecurityFilterChain loginSecurityFilterChain(HttpSecurity http, HttpTransportProperties transport)
			throws Exception {
		return http
				.securityMatcher("/login", "/logout", "/default-ui.css", ConsentPage.PATH, ProtectedResourceMetadata.PATH,
						ProtectedResourceMetadata.PATH + "/**")
				.authorizeHttpRequests(requests -> requests.requestMatchers(ConsentPage.PATH).authenticated()
						.anyRequest().permitAll())
				.cors(cors -> cors.configurationSource(McpSecurityConfiguration.cors(transport)))
				.formLogin(Customizer.withDefaults()).build();
	}

	@Bean
	@ConditionalOnMissingBean
	RegisteredClientRepository registeredClientRepository(McpAuthProperties auth, McpScopes scopes,
			ObjectProvider<DocumentClients.Source> documents) {
		RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
				.clientId(auth.oauth().clientId()).clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
				.redirectUris(uris -> uris.addAll(auth.oauth().redirectUris())).scope(OidcScopes.OPENID)
				.scope(OidcScopes.PROFILE).scopes(all -> all.addAll(scopes.all()))
				// The user decides which scopes the client gets
				.clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
				.build();
		return new DocumentClients(new InMemoryRegisteredClientRepository(client), auth.oauth().trustedClientHosts(),
				Set.copyOf(scopes.all()), documents.getIfAvailable(() -> new DocumentFetcher(PublicAddresses::contains)::fetch),
				InstantSource.system());
	}

	@Bean
	@ConditionalOnMissingBean
	OAuth2AuthorizationService authorizationService() {
		return new InMemoryOAuth2AuthorizationService();
	}

	@Bean
	@ConditionalOnMissingBean
	OAuth2AuthorizationConsentService authorizationConsentService() {
		return new RememberedConsents();
	}

	@Bean
	ConsentPage consentPage(OAuth2AuthorizationService authorizations, OAuth2AuthorizationConsentService consents,
			RegisteredClientRepository clients) {
		return new ConsentPage(authorizations, consents, clients);
	}

	@Bean
	AuthorizationServerSettings authorizationServerSettings(HttpTransportProperties http) {
		return AuthorizationServerSettings.builder().issuer(http.baseUrl()).build();
	}

	@Bean
	@ConditionalOnMissingBean
	JWKSource<SecurityContext> jwkSource(McpAuthProperties auth) {
		return new ImmutableJWKSet<>(new JWKSet(SigningKeyFile.loadOrCreate(auth.oauth().keyFile())));
	}

	/** For the endpoints of the authorization server itself, e.g. {@code /userinfo}. */
	@Bean
	@ConditionalOnMissingBean
	JwtDecoder jwtDecoder(JWKSource<SecurityContext> keys) {
		return OAuth2AuthorizationServerConfiguration.jwtDecoder(keys);
	}

	/** Access tokens name this endpoint as their audience, as MCP requires; ID tokens keep the client. */
	@Bean
	OAuth2TokenCustomizer<JwtEncodingContext> audienceCustomizer(HttpTransportProperties http) {
		return context -> {
			if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
				context.getClaims().audience(List.of(http.endpointUrl()));
			}
		};
	}

	@Bean
	McpTokenDecoder mcpTokenDecoder(JWKSource<SecurityContext> keys, HttpTransportProperties http) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(keys).build();
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(http.baseUrl()), new JwtAudienceValidator(http.endpointUrl())));
		return new McpTokenDecoder(decoder);
	}

	@Bean
	@ConditionalOnMissingBean
	UserDetailsService userDetailsService(SecurityUsersProperties properties) {
		PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
		return new InMemoryUserDetailsManager(properties.users().stream()
				.map(user -> User.withUsername(user.username()).password(encoder.encode(user.password()))
						.roles(user.roles().toArray(String[]::new)).build())
				.toList());
	}

	@Bean
	ProtectedResourceMetadata protectedResourceMetadata(HttpTransportProperties http, McpScopes scopes) {
		return new ProtectedResourceMetadata(http, scopes);
	}
}
