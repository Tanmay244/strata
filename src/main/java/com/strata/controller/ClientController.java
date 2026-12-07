package com.strata.controller;

import com.strata.dto.RegisterClientRequest;
import com.strata.dto.RegisterClientResponse;
import com.strata.service.ClientService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP entry point for registering independent client programs.
 *
 * <p>Exposes {@code POST /clients}. This path does not require a bearer token; every other
 * endpoint does. On success the response includes the new client id and the only copy of the
 * token the service will ever return.
 *
 * <p>AI-assisted; see docs/design/0001-client-identity.md.
 */
@RestController
@RequestMapping("/clients")
public class ClientController {

  private final ClientService service;

  /** Creates a controller that delegates registration to {@code service}. */
  public ClientController(ClientService service) {
    this.service = service;
  }

  /** Registers a client and answers {@code 201 Created} with the id and token. */
  @PostMapping
  public ResponseEntity<RegisterClientResponse> register(
      @RequestBody RegisterClientRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
  }
}
