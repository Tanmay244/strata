package com.strata.controller;

import com.strata.auth.TokenAuthFilter;
import com.strata.dto.ComputeConsensusResponse;
import com.strata.service.ConsensusService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP endpoint for Compute Consensus.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
@RestController
@RequestMapping("/analyses")
public class ConsensusController {

  private final ConsensusService service;

  public ConsensusController(ConsensusService service) {
    this.service = service;
  }

  /** Computes consensus for the evidence submitted to an analysis. */
  @PostMapping("/{analysisId}/consensus")
  public ResponseEntity<ComputeConsensusResponse> computeConsensus(
      @RequestAttribute(TokenAuthFilter.CLIENT_ID_ATTRIBUTE) String clientId,
      @PathVariable String analysisId) {
    return ResponseEntity.ok(service.computeConsensus(clientId, analysisId));
  }
}
