package com.strata.model;

import java.time.Instant;

/**
 * A decision-making topic that evidence is submitted against.
 *
 * <p>W3 per-client ownership and request ids (#35) AI-assisted (Claude Code); see
 * docs/ai-usage/siri-du.md.
 */
public class Analysis {

  private String analysisId;
  private String requestId;
  private String topic;
  private String description;
  private int minimumEvidenceCount;
  private AnalysisStatus status;
  private Instant createdAt;
  private String ownerClientId;

  /** Returns analysisId. */
  public String getAnalysisId() {
    return analysisId;
  }

  /** Sets analysisId. */
  public void setAnalysisId(String analysisId) {
    this.analysisId = analysisId;
  }

  /** Returns requestId. */
  public String getRequestId() {
    return requestId;
  }

  /** Sets requestId. */
  public void setRequestId(String requestId) {
    this.requestId = requestId;
  }

  /** Returns topic. */
  public String getTopic() {
    return topic;
  }

  /** Sets topic. */
  public void setTopic(String topic) {
    this.topic = topic;
  }

  /** Returns description. */
  public String getDescription() {
    return description;
  }

  /** Sets description. */
  public void setDescription(String description) {
    this.description = description;
  }

  /** Returns minimumEvidenceCount. */
  public int getMinimumEvidenceCount() {
    return minimumEvidenceCount;
  }

  /** Sets minimumEvidenceCount. */
  public void setMinimumEvidenceCount(int minimumEvidenceCount) {
    this.minimumEvidenceCount = minimumEvidenceCount;
  }

  /** Returns status. */
  public AnalysisStatus getStatus() {
    return status;
  }

  /** Sets status. */
  public void setStatus(AnalysisStatus status) {
    this.status = status;
  }

  /** Returns createdAt. */
  public Instant getCreatedAt() {
    return createdAt;
  }

  /** Sets createdAt. */
  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  /** Returns the id of the client that created this analysis; null for records that predate it. */
  public String getOwnerClientId() {
    return ownerClientId;
  }

  /** Sets the id of the client that created this analysis. */
  public void setOwnerClientId(String ownerClientId) {
    this.ownerClientId = ownerClientId;
  }

  /** Returns true when {@code clientId} is the client that created this analysis. */
  public boolean isOwnedBy(String clientId) {
    return ownerClientId != null && ownerClientId.equals(clientId);
  }
}
