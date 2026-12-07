package com.strata.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.strata.dto.RegisterClientRequest;
import com.strata.service.ClientService;
import com.strata.store.InMemoryClientStore;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Unit tests for {@link TokenAuthFilter} using the real client service and in-memory store.
 *
 * <p>Authorization header partitions: A1 valid bearer token (passes), A2 header missing (401), A3
 * wrong scheme (401), A4 empty token (401), A5 unknown token (401), A6 scheme letter-case variants
 * (pass). {@code POST /clients} remains unauthenticated.
 *
 * <p>AI-assisted.
 */
class TokenAuthFilterTest {

  private ClientService clients;
  private TokenAuthFilter filter;
  private String token;

  @BeforeEach
  void setUp() {
    clients = new ClientService(new InMemoryClientStore());
    filter = new TokenAuthFilter(clients);
    token = clients.register(new RegisterClientRequest("alice")).token();
  }

  private MockHttpServletResponse call(MockHttpServletRequest request, MockFilterChain chain)
      throws ServletException, IOException {
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(request, response, chain);
    return response;
  }

  private static MockHttpServletRequest request(String method, String uri, String authorization) {
    MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
    if (authorization != null) {
      request.addHeader("Authorization", authorization);
    }
    return request;
  }

  @Test
  void validTokenPassesAndSetsClientId() throws Exception {
    MockHttpServletRequest request = request("POST", "/analyses", "Bearer " + token);
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response = call(request, chain);

    assertEquals(200, response.getStatus());
    assertNotNull(chain.getRequest());
    assertEquals("cli-1", request.getAttribute(TokenAuthFilter.CLIENT_ID_ATTRIBUTE));
  }

  @Test
  void schemeIsCaseInsensitive() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    call(request("GET", "/analyses/ana-1/conflicts", "bEaReR " + token), chain);

    assertNotNull(chain.getRequest());
  }

  @Test
  void missingHeaderIsRejected() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response = call(request("POST", "/analyses", null), chain);

    assertEquals(401, response.getStatus());
    assertEquals("Bearer", response.getHeader("WWW-Authenticate"));
    assertEquals(TokenAuthFilter.UNAUTHORIZED_BODY, response.getContentAsString());
    assertNull(chain.getRequest());
  }

  @ParameterizedTest
  @ValueSource(strings = {"Basic abc", "Token abc", "Bearer", "Bearer ", "Bearer    ", "abc"})
  void malformedHeaderIsRejected(String header) throws Exception {
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response = call(request("POST", "/analyses", header), chain);

    assertEquals(401, response.getStatus());
    assertNull(chain.getRequest());
  }

  @Test
  void unknownTokenIsRejected() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response =
        call(request("POST", "/analyses", "Bearer not-a-real-token"), chain);

    assertEquals(401, response.getStatus());
    assertNull(chain.getRequest());
  }

  @Test
  void registrationNeedsNoToken() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response = call(request("POST", "/clients", null), chain);

    assertEquals(200, response.getStatus());
    assertNotNull(chain.getRequest());
  }

  @Test
  void otherMethodsOnClientsStillNeedToken() throws Exception {
    MockFilterChain chain = new MockFilterChain();

    MockHttpServletResponse response = call(request("GET", "/clients", null), chain);

    assertEquals(401, response.getStatus());
  }
}
