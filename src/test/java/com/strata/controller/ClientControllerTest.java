package com.strata.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.strata.common.GlobalExceptionHandler;
import com.strata.service.ClientService;
import com.strata.store.InMemoryClientStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * MockMvc tests for {@code POST /clients} using the real {@link ClientService} and store.
 *
 * <p>Covers successful registration (201 + token) and validation failures (400). AI-assisted.
 */
class ClientControllerTest {

  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    ClientService service = new ClientService(new InMemoryClientStore());
    mvc =
        MockMvcBuilders.standaloneSetup(new ClientController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  private org.springframework.test.web.servlet.ResultActions register(String body)
      throws Exception {
    return mvc.perform(post("/clients").contentType(MediaType.APPLICATION_JSON).content(body));
  }

  @Test
  void registersClient() throws Exception {
    register("{\"name\":\"alice-laptop\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.clientId").value("cli-1"))
        .andExpect(jsonPath("$.name").value("alice-laptop"))
        .andExpect(jsonPath("$.token").isString())
        .andExpect(jsonPath("$.createdAt").exists());
  }

  @Test
  void rejectsMissingName() throws Exception {
    register("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("name is required"));
  }

  @Test
  void rejectsBlankName() throws Exception {
    register("{\"name\":\"   \"}").andExpect(status().isBadRequest());
  }

  @Test
  void rejectsNameLongerThanLimit() throws Exception {
    register("{\"name\":\"" + "a".repeat(101) + "\"}").andExpect(status().isBadRequest());
  }

  @Test
  void rejectsMalformedJson() throws Exception {
    register("{not json").andExpect(status().isBadRequest());
  }
}
