package com.strata.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void invalidRequestMapsTo400() {
    ResponseEntity<Map<String, String>> response =
        handler.handleInvalidRequest(new InvalidRequestException("bad"));

    assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    assertEquals("bad", response.getBody().get("error"));
  }

  @Test
  void notFoundMapsTo404() {
    assertEquals(
        HttpStatus.NOT_FOUND,
        handler.handleNotFound(new ResourceNotFoundException("x")).getStatusCode());
  }

  @Test
  void conflictMapsTo409() {
    assertEquals(
        HttpStatus.CONFLICT, handler.handleConflict(new ConflictException("x")).getStatusCode());
  }

  @Test
  void unprocessableMapsTo422() {
    assertEquals(
        HttpStatus.UNPROCESSABLE_ENTITY,
        handler.handleUnprocessable(new UnprocessableException("x")).getStatusCode());
  }

  // AI-generated (Claude Code): tests for the unified error format, finding L7.
  @Test
  void unexpectedExceptionMapsTo500WithoutLeakingTheMessage() {
    ResponseEntity<Map<String, String>> response =
        handler.handleUnexpected(new IllegalStateException("secret internals"));

    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    assertEquals("Internal server error", response.getBody().get("error"));
  }

  @Test
  void missingMessageFallsBackToTheStatusReason() {
    ResponseEntity<Map<String, String>> response =
        handler.handleNotImplemented(new UnsupportedOperationException());

    assertEquals(HttpStatus.NOT_IMPLEMENTED, response.getStatusCode());
    assertEquals("Not Implemented", response.getBody().get("error"));
  }

  @Test
  void responseStatusExceptionKeepsItsStatusAndReason() throws Exception {
    ResponseEntity<Object> response = handler.handleException(
        new ResponseStatusException(HttpStatus.CONFLICT, "Analysis is already closed"),
        new ServletWebRequest(new MockHttpServletRequest()));

    assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    assertEquals(Map.of("error", "Analysis is already closed"), response.getBody());
    assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
  }
}
