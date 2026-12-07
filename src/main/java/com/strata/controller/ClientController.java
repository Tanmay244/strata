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

/** HTTP endpoint for registering client programs. AI-generated (Claude Code). */
@RestController
@RequestMapping("/clients")
public class ClientController {

  private final ClientService service;

  public ClientController(ClientService service) {
    this.service = service;
  }

  /** Registers a client. Answers 201 with the client id and its token. */
  @PostMapping
  public ResponseEntity<RegisterClientResponse> register(
      @RequestBody RegisterClientRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
  }
}
