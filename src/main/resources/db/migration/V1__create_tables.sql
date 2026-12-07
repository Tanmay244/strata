-- Initial schema for the Postgres store (W2, issue #30).
-- AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
--
-- Record ids keep the "<prefix>-<n>" shape the API already returns (ana-1, ev-2, con-5, dec-6),
-- drawn from one shared sequence so ids stay unique across record types, as in InMemoryStore.
-- The client_id columns are nullable for now: W3 (#35) fills them when records are scoped to
-- the client that created them.

CREATE SEQUENCE strata_id_seq;
CREATE SEQUENCE client_id_seq;

CREATE TABLE clients (
  client_id   TEXT PRIMARY KEY,
  name        TEXT NOT NULL CHECK (length(name) BETWEEN 1 AND 100),
  token_hash  CHAR(64) NOT NULL UNIQUE,
  created_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE analyses (
  analysis_id             TEXT PRIMARY KEY,
  client_id               TEXT REFERENCES clients (client_id),
  request_id              TEXT NOT NULL,
  topic                   TEXT NOT NULL,
  description             TEXT,
  minimum_evidence_count  INTEGER NOT NULL CHECK (minimum_evidence_count >= 1),
  status                  TEXT NOT NULL CHECK (status IN ('OPEN', 'READY', 'FINALIZED')),
  created_at              TIMESTAMPTZ NOT NULL
);

CREATE TABLE evidence (
  evidence_id                  TEXT PRIMARY KEY,
  analysis_id                  TEXT NOT NULL REFERENCES analyses (analysis_id),
  client_id                    TEXT REFERENCES clients (client_id),
  request_id                   TEXT NOT NULL,
  source_id                    TEXT NOT NULL,
  claim                        TEXT NOT NULL,
  evidence_type                TEXT NOT NULL,
  confidence_score             DOUBLE PRECISION NOT NULL
                                 CHECK (confidence_score BETWEEN 0 AND 1),
  normalized_confidence_score  DOUBLE PRECISION NOT NULL
                                 CHECK (normalized_confidence_score BETWEEN 0 AND 1),
  -- json (not jsonb) keeps the text exactly as the service wrote it, so a replayed request
  -- compares equal to the stored metadata.
  metadata                     JSON NOT NULL,
  submitted_at                 TIMESTAMPTZ NOT NULL,
  acceptance_status            TEXT NOT NULL CHECK (acceptance_status IN ('ACCEPTED', 'REJECTED'))
);

-- Evidence is always read per analysis (L11: no full scans).
CREATE INDEX evidence_analysis_id_idx ON evidence (analysis_id);

-- One consensus result per analysis.
CREATE TABLE consensus_results (
  consensus_result_id         TEXT PRIMARY KEY,
  analysis_id                 TEXT NOT NULL UNIQUE REFERENCES analyses (analysis_id),
  consensus_claim             TEXT NOT NULL,
  consensus_confidence_score  DOUBLE PRECISION NOT NULL,
  evidence_count              INTEGER NOT NULL CHECK (evidence_count >= 0),
  created_at                  TIMESTAMPTZ NOT NULL
);

-- One final decision per analysis: a second finalize cannot insert a second row (L5).
CREATE TABLE final_decisions (
  decision_id                   TEXT PRIMARY KEY,
  analysis_id                   TEXT NOT NULL UNIQUE REFERENCES analyses (analysis_id),
  client_id                     TEXT REFERENCES clients (client_id),
  request_id                    TEXT NOT NULL,
  consensus_result_id           TEXT NOT NULL REFERENCES consensus_results (consensus_result_id),
  final_decision                TEXT NOT NULL,
  minimum_confidence_threshold  DOUBLE PRECISION
                                  CHECK (minimum_confidence_threshold BETWEEN 0 AND 1),
  confidence_score              DOUBLE PRECISION NOT NULL,
  supporting_evidence_ids       JSON NOT NULL,
  finalized_at                  TIMESTAMPTZ NOT NULL
);

-- Idempotency receipts: which record a requestId created, per operation (#31).
-- client_id is '' until #35 scopes requestIds per client; it is part of the key so that change
-- needs no new primary key.
CREATE TABLE idempotency_receipts (
  client_id   TEXT NOT NULL DEFAULT '',
  operation   TEXT NOT NULL,
  request_id  TEXT NOT NULL,
  record_id   TEXT NOT NULL,
  created_at  TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (client_id, operation, request_id)
);

-- Supports deleting receipts older than the retention period.
CREATE INDEX idempotency_receipts_created_at_idx ON idempotency_receipts (created_at);
