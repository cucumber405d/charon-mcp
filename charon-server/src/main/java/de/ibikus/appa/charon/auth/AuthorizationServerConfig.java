package de.ibikus.appa.charon.auth;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import de.ibikus.appa.charon.transport.http.HttpTransportProperties;
import de.ibikus.appa.charon.security.McpAuthFilter;
import de.ibikus.appa.charon.security.McpAuthProperties;
import de.ibikus.appa.charon.security.SecurityUsersProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EnableConfigurationProperties(SecurityUsersProperties.class)
@Configuration
public class AuthorizationServerConfig {

  private static final Logger log = LoggerFactory.getLogger(AuthorizationServerConfig.class);

  private static final Set<String> SENSITIVE_PARAMS = Set.of(
      "code", "client_secret", "refresh_token", "assertion", "password", "code_verifier"
  );

  // --------- логгер запросов к oauth/oidc ---------

  @Bean
  OncePerRequestFilter oauthEndpointsRequestLoggingFilter() {
    return new OncePerRequestFilter() {

      @Override
      protected boolean shouldNotFilter(HttpServletRequest request) {
        String p = request.getRequestURI();
        return !(p.startsWith("/oauth2/") || p.startsWith("/.well-known/") || p.startsWith("/connect/"));
      }

      @Override
      protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
          throws ServletException, IOException {

        String method = request.getMethod();
        String uri = request.getRequestURI();
        String safeQuery = maskQuery(request.getQueryString());
        String ua = request.getHeader("User-Agent");

        long start = System.currentTimeMillis();
        try {
          log.info("[OAUTH-IN] {} {}{}", method, uri, safeQuery == null ? "" : "?" + safeQuery);
          filterChain.doFilter(request, response);
        } finally {
          log.info("[OAUTH-OUT] {} {} -> {} ({} ms)", method, uri, response.getStatus(), System.currentTimeMillis() - start);
        }
      }

      private String maskQuery(String query) {
        if (query == null || query.isBlank()) return query;
        String[] parts = query.split("&");
        for (int i = 0; i < parts.length; i++) {
          int eq = parts[i].indexOf('=');
          if (eq > 0) {
            String key = parts[i].substring(0, eq);
            if (SENSITIVE_PARAMS.contains(key)) {
              parts[i] = key + "=***";
            }
          }
        }
        return String.join("&", parts);
      }
    };
  }

  // --------- CHAIN #1: Authorization Server ---------

  @Bean
  @Order(1)
  SecurityFilterChain authorizationServerSecurityFilterChain(
      HttpSecurity http,
      OncePerRequestFilter oauthEndpointsRequestLoggingFilter
  ) throws Exception {

    // Spring Security 7: the authorization server is part of Spring Security and configured through the DSL.
    OAuth2AuthorizationServerConfigurer authorizationServer = new OAuth2AuthorizationServerConfigurer();
    http
        .securityMatcher(authorizationServer.getEndpointsMatcher())
        .with(authorizationServer, as -> as.oidc(Customizer.withDefaults()))
        .authorizeHttpRequests(auth -> auth.anyRequest().authenticated());

    http
        .addFilterBefore(oauthEndpointsRequestLoggingFilter, BearerTokenAuthenticationFilter.class)
        .cors(Customizer.withDefaults())
        .csrf(AbstractHttpConfigurer::disable)
        // ключевое: не 401, а редирект на /login
        .exceptionHandling(ex -> ex.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")));

    return http.build();
  }

  // --------- CHAIN #2: Web app (/login, /error, etc.) ---------
  // Catch-all chain without a securityMatcher: it must come AFTER the /mcp/** chains (10, 11),
  // otherwise it matches /mcp first and permits every request in api-key and oauth modes.

  @Bean
  @Order(100)
  SecurityFilterChain appSecurityFilterChain(HttpSecurity http) throws Exception {
    http
        .cors(Customizer.withDefaults())
        .csrf(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/login", "/error").permitAll()
            .requestMatchers("/health", "/actuator/**").permitAll()
            .requestMatchers("/.well-known/**").permitAll()
            .anyRequest().permitAll()
        )
        // создаёт дефолтную страницу логина, если своей нет
        .formLogin(Customizer.withDefaults());

    return http.build();
  }

  // --------- CHAIN #3a: MCP open (mode=none) ---------

  @Bean
  @Order(10)
  @ConditionalOnProperty(name = "mcp.auth.mode", havingValue = "none", matchIfMissing = true)
  SecurityFilterChain mcpOpenChain(HttpSecurity http) throws Exception {
    http
        .securityMatcher("/mcp/**")
        .cors(Customizer.withDefaults())
        .csrf(AbstractHttpConfigurer::disable)
        .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());

    log.info("[MCP] auth mode=none -> /mcp/** permitAll");
    return http.build();
  }

  // --------- CHAIN #3b: MCP secure (mode != none) ---------

  @Bean
  @Order(11)
  @ConditionalOnExpression("'${mcp.auth.mode:none}' != 'none'")
  SecurityFilterChain mcpSecureChain(HttpSecurity http, McpAuthFilter mcpAuthFilter,
      McpAuthProperties authProps) throws Exception {
    http
        .securityMatcher("/mcp/**")
        .cors(Customizer.withDefaults())
        .csrf(csrf -> csrf.ignoringRequestMatchers("/mcp/**"))
        .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
        .addFilterBefore(mcpAuthFilter, BearerTokenAuthenticationFilter.class);

    if (authProps.getMode() == McpAuthProperties.Mode.oauth) {
      // oauth: the client (e.g. MCP Inspector) sends a Bearer JWT issued by this server
      http.oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults()));
    } else {
      // api-key: the key also arrives as "Bearer <key>"; a JWT decoder here would reject it.
      // McpAuthFilter authenticates valid keys, everything else ends in 401.
      http.exceptionHandling(ex -> ex.authenticationEntryPoint(
          (req, res, e) -> res.sendError(jakarta.servlet.http.HttpServletResponse.SC_UNAUTHORIZED)));
    }

    log.info("[MCP] auth mode!=none -> /mcp/** authenticated");
    return http.build();
  }

  // --------- OAuth client registration ---------

  @Bean
  RegisteredClientRepository registeredClientRepository() {
    RegisteredClient mcpInspector =
        RegisteredClient.withId(UUID.randomUUID().toString())
            .clientId("mcp-inspector")
            .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
            // MCP Inspector callback’и (обязательно оба, т.к. он реально использует /debug)
            .redirectUri("http://localhost:6274/oauth/callback")
            .redirectUri("http://localhost:6274/oauth/callback/debug")
            .scope(OidcScopes.OPENID)
            .scope(OidcScopes.PROFILE)
            .scope("mcp")
            .clientSettings(ClientSettings.builder()
                .requireProofKey(true)
                .requireAuthorizationConsent(false)
                .build())
            .build();

    log.info("[OAUTH-CLIENT] registered client_id='{}' redirect_uris={}",
        mcpInspector.getClientId(), mcpInspector.getRedirectUris());

    return new InMemoryRegisteredClientRepository(mcpInspector);
  }

  @Bean
  AuthorizationServerSettings authorizationServerSettings() {
    return AuthorizationServerSettings.builder()
        .issuer("http://localhost:8080")
        .build();
  }

  @Bean
  JWKSource<SecurityContext> jwkSource() throws Exception {
    KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
    kpg.initialize(2048);
    KeyPair kp = kpg.generateKeyPair();

    RSAPublicKey publicKey = (RSAPublicKey) kp.getPublic();
    RSAPrivateKey privateKey = (RSAPrivateKey) kp.getPrivate();

    RSAKey rsaKey = new RSAKey.Builder(publicKey)
        .privateKey(privateKey)
        .keyID(UUID.randomUUID().toString())
        .build();

    return new ImmutableJWKSet<>(new JWKSet(rsaKey));
  }

  @Bean
  JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
    return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
  }

  @Bean
  UserDetailsService userDetailsService(SecurityUsersProperties props) {
      PasswordEncoder encoder =
          PasswordEncoderFactories.createDelegatingPasswordEncoder();

      var users = props.getUsers().stream()
          .map(u -> User.withUsername(u.getUsername())
              .password(encoder.encode(u.getPassword()))
              .roles(u.getRoles().toArray(String[]::new))
              .build()
          )
          .toList();

      return new InMemoryUserDetailsManager(users);
  }

  @Bean
  ApplicationListener<AuthenticationSuccessEvent> onAuthSuccess() {
    return e -> log.info("[AUTH-SUCCESS] {}", e.getAuthentication().getName());
  }

  @Bean
  ApplicationListener<AbstractAuthenticationFailureEvent> onAuthFailure() {
    return e -> log.warn("[AUTH-FAIL] {}", e.getException().getClass().getSimpleName());
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(HttpTransportProperties http) {
    CorsConfiguration cfg = new CorsConfiguration();
    cfg.setAllowedOrigins(List.copyOf(http.allowedOrigins()));
    cfg.addAllowedMethod("*");
    cfg.addAllowedHeader("*");
    // Browser clients must be able to read the session id of the initialize response
    cfg.addExposedHeader("Mcp-Session-Id");
    cfg.setAllowCredentials(true);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", cfg);
    return source;
  }

  @Bean
  McpAuthFilter mcpAuthFilter(McpAuthProperties props) {
    return new McpAuthFilter(props, List.of("/health", "/actuator/**"));
  }

  // --------- oauth-protected-resource metadata ---------

  @RestController
  static class ProtectedResourceMetadataController {

    @GetMapping("/.well-known/oauth-protected-resource")
    public Map<String, Object> prMetadataRoot() {
      return Map.of(
          "resource", "http://localhost:8080",
          "authorization_servers", List.of("http://localhost:8080"),
          "scopes_supported", List.of("openid", "profile", "mcp")
      );
    }

    @GetMapping("/.well-known/oauth-protected-resource/mcp")
    public Map<String, Object> prMetadataMcp() {
      return Map.of(
          "resource", "http://localhost:8080/mcp",
          "authorization_servers", List.of("http://localhost:8080"),
          "scopes_supported", List.of("openid", "profile", "mcp")
      );
    }
  }
}
