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
 * Requires {@code Authorization: Bearer <token>} on every request except client registration.
 * An unknown or missing token is answered with 401; a known token sets the request attribute
 * {@link #CLIENT_ID_ATTRIBUTE} to the caller's client id. AI-generated (Claude Code); see
 * docs/design/0001-client-identity.md.
 */
@Component
public class TokenAuthFilter extends OncePerRequestFilter {

  /** Request attribute holding the authenticated client id. */
  public static final String CLIENT_ID_ATTRIBUTE = "strata.clientId";

  static final String UNAUTHORIZED_BODY = "{\"error\":\"Missing or invalid token\"}";
  private static final String BEARER_PREFIX = "bearer ";

  private final ClientService clients;

  public TokenAuthFilter(ClientService clients) {
    this.clients = clients;
  }

  /** Client registration is the only endpoint that works without a token. */
  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return "POST".equals(request.getMethod()) && "/clients".equals(request.getRequestURI());
  }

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

  /** Returns the token from the Authorization header, or null when absent or not a bearer. */
  private static String extractToken(HttpServletRequest request) {
    String header = request.getHeader("Authorization");
    if (header == null || !header.toLowerCase(Locale.ROOT).startsWith(BEARER_PREFIX)) {
      return null;
    }
    return header.substring(BEARER_PREFIX.length()).strip();
  }
}
