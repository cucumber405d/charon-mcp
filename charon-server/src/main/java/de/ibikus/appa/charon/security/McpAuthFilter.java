package de.ibikus.appa.charon.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

//@Configuration
public class McpAuthFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(McpAuthFilter.class);

  private final McpAuthProperties props;
  private final List<String> permitAll;
  private final AntPathMatcher matcher = new AntPathMatcher();

  public McpAuthFilter(McpAuthProperties props, List<String> permitAll) {
    this.props = props;
    this.permitAll = permitAll;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    // ВАЖНО: мы хотим "проходить" через фильтр и логировать, поэтому не исключаем тут OAuth пути.
    // Исключаем только OPTIONS (preflight), чтобы не мешать CORS.
    return "OPTIONS".equalsIgnoreCase(request.getMethod());
  }

  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
	  
	  System.out.println("McpAuthFilter HIT " + req.getMethod() + " " + req.getRequestURI());

    String traceId = firstNonBlank(MDC.get("traceId"), MDC.get("trace_id"), MDC.get("X-B3-TraceId"), "-");
    String spanId  = firstNonBlank(MDC.get("spanId"),  MDC.get("span_id"),  MDC.get("X-B3-SpanId"),  "-");
    MDC.put("traceId", traceId);
    MDC.put("spanId", spanId);

    String method = req.getMethod();
    String path   = req.getRequestURI();

    log.info("IN  traceId={} spanId={} mode={} {} {} ct={} accept={} ua={} rpcMethod={} params={}",
        traceId, spanId, props.getMode(), method, path,
        safeHeader(req, "Content-Type"),
        safeHeader(req, "Accept"),
        safeHeader(req, "User-Agent"),
        safeRpcMethod(req),
        prettyParams(req.getParameterMap())
    );

    try {
    	/*
      // 1) Если это OAuth/OIDC эндпоинт — НЕ трогаем, отдаём управление AuthorizationServerConfig
      if (isOAuthOrOidcEndpoint(path)) {
        log.debug("PASS traceId={} spanId={} reason=OAUTH_ENDPOINT {} {}", traceId, spanId, method, path);
        chain.doFilter(req, res);
        return;
      }

      // 2) Если пришёл Bearer JWT — НЕ пытаемся валидировать как API key, отдаём Resource Server
      if (hasBearerJwt(req)) {
        log.debug("PASS traceId={} spanId={} reason=BEARER_JWT {} {}", traceId, spanId, method, path);
        chain.doFilter(req, res);
        return;
      }

      // 3) PermitAll паттерны (если нужно)
      if (isPermitAll(path)) {
        log.debug("PASS traceId={} spanId={} reason=PERMIT_ALL {} {}", traceId, spanId, method, path);
        chain.doFilter(req, res);
        return;
      }
*/
      // 4) Режимы
      switch (props.getMode()) {
      
        case none -> chain.doFilter(req, res);

        // Раньше было 501. Теперь "oauth" режим означает: фильтр НЕ авторизует, только логирует.
        case oauth -> {
          log.debug("PASS traceId={} spanId={} reason=OAUTH_MODE {} {}", traceId, spanId, method, path);
          chain.doFilter(req, res);
        }

        case api_key -> {
          // Если заголовок с ключом есть — проверяем. Если валиден — ставим Authentication и пропускаем.
          // Если заголовка нет — пропускаем дальше (возможно, downstream потребует JWT и вернёт 401).
          String headerVal = req.getHeader(props.getHeader());
          if (headerVal == null || headerVal.isBlank()) {
            log.debug("PASS traceId={} spanId={} reason=NO_APIKEY_HEADER {} {}", traceId, spanId, method, path);
            chain.doFilter(req, res);
            return;
          }

          if (isAuthorizedByApiKey(headerVal)) {
            // Ставим "локальную" аутентификацию, чтобы .authenticated() на /mcp/** прошёл без JWT
            var auth = new UsernamePasswordAuthenticationToken(
                "api-key",
                null,
                List.of(new SimpleGrantedAuthority("SCOPE_mcp"))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);

            log.info("ALLOW traceId={} spanId={} reason=API_KEY {} {}", traceId, spanId, method, path);
            chain.doFilter(req, res);
          } else {
            log.warn("DENY traceId={} spanId={} reason=INVALID_API_KEY {} {}", traceId, spanId, method, path);
            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            res.setHeader("WWW-Authenticate", "ApiKey"); // чтобы отличать от Bearer
            res.getWriter().write("Unauthorized");
          }
        }
      }
    } finally {
      // чистим SecurityContext только если ты НЕ хочешь, чтобы он тек между фильтрами (обычно не надо чистить здесь).
      // SecurityContext очищается SecurityContextHolderFilter-ом, но если нужно явно:
      // SecurityContextHolder.clearContext();

      MDC.remove("traceId");
      MDC.remove("spanId");
    }
  }

  private boolean isPermitAll(String path) {
    for (String pattern : permitAll) {
      if (matcher.match(pattern, path)) return true;
    }
    return false;
  }

  private boolean isOAuthOrOidcEndpoint(String path) {
    // Spring Authorization Server
    if (path.startsWith("/oauth2/")) return true;
    // OIDC / OAuth metadata
    if (path.startsWith("/.well-known/")) return true;
    // login pages
    if (path.equals("/login") || path.startsWith("/login/")) return true;
    // (опционально) error
    if (path.equals("/error")) return true;
    return false;
  }

  private boolean hasBearerJwt(HttpServletRequest req) {
    String auth = req.getHeader("Authorization");
    if (auth == null) return false;
    if (!auth.startsWith("Bearer ")) return false;

    String token = auth.substring("Bearer ".length()).trim();
    // грубая эвристика JWT: три части через точку
    int dot1 = token.indexOf('.');
    if (dot1 < 0) return false;
    int dot2 = token.indexOf('.', dot1 + 1);
    return dot2 > dot1;
  }

  private boolean isAuthorizedByApiKey(String headerVal) {
    List<String> validKeys = props.resolvedKeys();
    if (validKeys.isEmpty()) {
      log.warn("auth.misconfig reason=NO_KEYS_CONFIGURED");
      return false;
    }

    String token = extractToken(headerVal);
    if (token == null || token.isBlank()) return false;

    for (String k : validKeys) {
      if (constantTimeEquals(token, k)) return true;
    }
    return false;
  }

  private String extractToken(String headerVal) {
    String prefix = props.getBearerPrefix();
    if (props.getHeader().equalsIgnoreCase("Authorization")) {
      if (!headerVal.startsWith(prefix)) return null;
      return headerVal.substring(prefix.length()).trim();
    }
    return headerVal.trim();
  }

  private boolean constantTimeEquals(String a, String b) {
    return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  // ---------- helpers ----------
  private String safeHeader(HttpServletRequest req, String name) {
    String v = req.getHeader(name);
    return (v == null || v.isBlank()) ? "-" : v;
  }

  private String safeRpcMethod(HttpServletRequest req) {
    String m = req.getParameter("method");
    if (m != null && !m.isBlank()) return m;
    m = req.getHeader("X-Rpc-Method");
    return (m == null || m.isBlank()) ? "-" : m;
  }

  private String prettyParams(Map<String, String[]> params) {
    if (params == null || params.isEmpty()) return "{}";
    StringBuilder sb = new StringBuilder("{");
    boolean first = true;
    for (Map.Entry<String, String[]> e : params.entrySet()) {
      String key = e.getKey();
      if (looksSensitive(key)) continue;
      if (!first) sb.append(", ");
      first = false;
      sb.append(key).append("=");
      String[] vals = e.getValue();
      if (vals == null) sb.append("null");
      else if (vals.length == 1) sb.append(truncate(vals[0], 200));
      else {
        sb.append("[");
        for (int i = 0; i < vals.length; i++) {
          if (i > 0) sb.append(", ");
          sb.append(truncate(vals[i], 200));
        }
        sb.append("]");
      }
    }
    sb.append("}");
    return sb.toString();
  }

  private boolean looksSensitive(String key) {
    String k = key.toLowerCase();
    return k.contains("token") || k.contains("secret") || k.contains("password")
        || k.contains("authorization") || k.contains("apikey");
  }

  private String truncate(String s, int max) {
    if (s == null) return "null";
    if (s.length() <= max) return s;
    return s.substring(0, max) + "...";
  }

  private String firstNonBlank(String... vals) {
    for (String v : vals) {
      if (v != null && !v.isBlank()) return v;
    }
    return "-";
  }
  
  @Bean
  FilterRegistrationBean<McpAuthFilter> mcpAuthFilterRegistration(McpAuthProperties props) {
    var reg = new FilterRegistrationBean<McpAuthFilter>();
    reg.setFilter(new McpAuthFilter(props, List.of(
        "/health",
        "/actuator/**"
    )));
    reg.addUrlPatterns("/*");
    reg.setOrder(0); // максимально рано
    return reg;
  }
}
