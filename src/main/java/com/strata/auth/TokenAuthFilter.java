package com.strata.auth;

import com.strata.service.ClientService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Servlet filter that authenticates callers before they reach any analysis endpoint.
 *
 * <p>Every request except {@code POST /clients} must carry {@code Authorization: Bearer <token>}.
 * A missing or unknown token is rejected with HTTP 401 and a small JSON error body. A valid token
 * is resolved to a client id and stored on the request as {@link #CLIENT_ID_ATTRIBUTE} for later
 * handlers. Design notes: {@code docs/design/0001-client-identity.md}.
 *
 * <p>AI-assisted; see docs/design/0001-client-identity.md and the team AI usage logs.
 */
@Component
public class TokenAuthFilter extends OncePerRequestFilter {

  /** Request attribute holding the authenticated client id (for example {@code cli-1}). */
  public static final String CLIENT_ID_ATTRIBUTE = "strata.clientId";

  static final String UNAUTHORIZED_BODY = "{\"error\":\"Missing or invalid token\"}";
  private static final String BEARER_PREFIX = "bearer ";

  private final ClientService clients;

  /** Creates a filter that validates tokens through {@code clients}. */
  public TokenAuthFilter(ClientService clients) {
    this.clients = clients;
  }

  /** Skips authentication for client registration only. */
  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return "POST".equals(request.getMethod()) && "/clients".equals(request.getRequestURI());
  }

  /**
   * Rejects unauthenticated calls with 401, or attaches the client id and continues the chain.
   */
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<String> clientId = clients.authenticate(extractToken(request));
    if (clientId.isEmpty()) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setHeader("WWW-Authenticate", "Bearer");
      response.setContentType("application/json");
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      response.getWriter().write(UNAUTHORIZED_BODY);
      return;
    }
    request.setAttribute(CLIENT_ID_ATTRIBUTE, clientId.get());
    chain.doFilter(request, response);
  }

  /** Returns the bearer token from the Authorization header, or null when absent or malformed. */
  private static String extractToken(HttpServletRequest request) {
    String header = request.getHeader("Authorization");
    if (header == null || !header.toLowerCase(Locale.ROOT).startsWith(BEARER_PREFIX)) {
      return null;
    }
    return header.substring(BEARER_PREFIX.length()).strip();
  }
}
