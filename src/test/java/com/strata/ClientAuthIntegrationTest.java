package com.strata;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Internal integration test for client registration plus authenticated analysis calls.
 *
 * <p>Runs the full Spring context so the bearer-token filter, controllers, services, and stores
 * cooperate end to end. AI-assisted.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ClientAuthIntegrationTest {

  private static final String CREATE_BODY = "{\"requestId\":\"%s\",\"topic\":\"Which laptop?\"}";

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper mapper;

  private String registerAndGetToken(String name) throws Exception {
    String json =
        mvc.perform(
                post("/clients")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"" + name + "\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return mapper.readTree(json).get("token").asText();
  }

  @Test
  void registeredClientCanCallProtectedEndpoint() throws Exception {
    String token = registerAndGetToken("alice-laptop");

    mvc.perform(
            post("/analyses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(String.format(CREATE_BODY, "int-alice-1")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("OPEN"));
  }

  @Test
  void requestWithoutTokenIsRejected() throws Exception {
    mvc.perform(
            post("/analyses")
                .contentType(MediaType.APPLICATION_JSON)
                .content(String.format(CREATE_BODY, "int-none-1")))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"))
        .andExpect(jsonPath("$.error").value("Missing or invalid token"));
  }

  @Test
  void requestWithUnknownTokenIsRejected() throws Exception {
    mvc.perform(get("/analyses/ana-1/conflicts").header("Authorization", "Bearer bogus"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void twoClientsHaveIndependentTokens() throws Exception {
    String alice = registerAndGetToken("alice");
    String daniel = registerAndGetToken("daniel");

    for (String token : new String[] {alice, daniel}) {
      mvc.perform(
              post("/analyses")
                  .header("Authorization", "Bearer " + token)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(String.format(CREATE_BODY, "int-two-" + token.substring(0, 6))))
          .andExpect(status().isCreated());
    }
  }
}
