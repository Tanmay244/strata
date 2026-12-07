package com.strata.store;

import com.strata.model.Client;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Postgres-backed {@link ClientStore}, active when {@code strata.store=postgres}. Clients are
 * looked up by token hash; the raw token is never stored.
 *
 * <p>AI-assisted (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
@Component
@ConditionalOnProperty(name = "strata.store", havingValue = "postgres")
public class JdbcClientStore implements ClientStore {

  private final JdbcClient jdbc;

  /** Creates a store that runs SQL through {@code jdbc}. */
  public JdbcClientStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public String newClientId() {
    Long next = jdbc.sql("SELECT nextval('client_id_seq')").query(Long.class).single();
    return "cli-" + next;
  }

  @Override
  public Client save(Client client) {
    jdbc.sql("""
            INSERT INTO clients (client_id, name, token_hash, created_at)
            VALUES (:id, :name, :tokenHash, :createdAt)
            """)
        .param("id", client.clientId())
        .param("name", client.name())
        .param("tokenHash", client.tokenHash())
        .param("createdAt", OffsetDateTime.ofInstant(client.createdAt(), ZoneOffset.UTC))
        .update();
    return client;
  }

  @Override
  public Optional<Client> findByTokenHash(String tokenHash) {
    return jdbc.sql("SELECT * FROM clients WHERE token_hash = :tokenHash")
        .param("tokenHash", tokenHash)
        .query(JdbcClientStore::toClient)
        .optional();
  }

  private static Client toClient(ResultSet row, int rowNumber) throws SQLException {
    return new Client(
        row.getString("client_id"),
        row.getString("name"),
        row.getString("token_hash"),
        row.getObject("created_at", OffsetDateTime.class).toInstant());
  }
}
