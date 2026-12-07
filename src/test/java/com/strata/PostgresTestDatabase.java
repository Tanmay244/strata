package com.strata;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.strata.store.JdbcClientStore;
import com.strata.store.JdbcStrataStore;
import java.util.Locale;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * The real Postgres database the external-integration tests run against, shared by all of them
 * and migrated once with the production Flyway scripts.
 *
 * <p>Where it comes from, in order:
 * <ol>
 *   <li>{@code STRATA_TEST_POSTGRES_URL} (with {@code _USER} and {@code _PASSWORD}), as an
 *       environment variable or a {@code strata.test.postgres.*} system property: any Postgres you
 *       already run. Its tables are emptied before each test, so never point it at real data.
 *   <li>Otherwise a throwaway {@code postgres:16-alpine} container from Testcontainers. CI uses
 *       this; it needs Docker.
 * </ol>
 * With neither, {@link #isAvailable()} is false and the Postgres tests are skipped, not failed.
 *
 * <p>AI-generated (Claude Code); see docs/ai-usage/tushar-mittal.md.
 */
public final class PostgresTestDatabase {

  private static final String IMAGE = "postgres:16-alpine";

  private static DataSource dataSource;
  private static String url;
  private static String user;
  private static String password;

  private PostgresTestDatabase() {}

  /** True when a configured database or Docker is available. Used by {@code @EnabledIf}. */
  public static boolean isAvailable() {
    return setting("url") != null || DockerClientFactory.instance().isDockerAvailable();
  }

  /** Returns the migrated data source, starting the container on first use. */
  public static synchronized DataSource dataSource() {
    if (dataSource == null) {
      if (setting("url") != null) {
        url = setting("url");
        user = setting("user");
        password = setting("password");
      } else {
        PostgreSQLContainer<?> container = new PostgreSQLContainer<>(IMAGE);
        container.start();
        url = container.getJdbcUrl();
        user = container.getUsername();
        password = container.getPassword();
      }
      dataSource = new DriverManagerDataSource(url, user, password);
      Flyway.configure().dataSource(dataSource).load().migrate();
    }
    return dataSource;
  }

  /** JDBC URL of the database, for Spring properties. */
  public static String url() {
    dataSource();
    return url;
  }

  /** User name of the database, for Spring properties. */
  public static String user() {
    dataSource();
    return user;
  }

  /** Password of the database, for Spring properties. */
  public static String password() {
    dataSource();
    return password;
  }

  /** Deletes every row and restarts the id sequences, so each test starts from an empty store. */
  public static void empty() {
    JdbcClient jdbc = JdbcClient.create(dataSource());
    jdbc.sql("""
        TRUNCATE idempotency_receipts, final_decisions, consensus_results, evidence, analyses,
                 clients
        """).update();
    jdbc.sql("ALTER SEQUENCE strata_id_seq RESTART").update();
    jdbc.sql("ALTER SEQUENCE client_id_seq RESTART").update();
  }

  /** Returns a {@link JdbcStrataStore} over the emptied database. */
  public static JdbcStrataStore emptyStore() {
    empty();
    // Analyses point at their owner, so the client ids the tests use must exist.
    JdbcClient.create(dataSource()).sql("""
        INSERT INTO clients (client_id, name, token_hash, created_at) VALUES
          ('cli-owner', 'test owner', repeat('a', 64), now()),
          ('cli-other', 'test other', repeat('b', 64), now())
        """).update();
    return new JdbcStrataStore(
        JdbcClient.create(dataSource()),
        new ObjectMapper(),
        new DataSourceTransactionManager(dataSource()));
  }

  /** Returns a {@link JdbcClientStore} over the emptied database. */
  public static JdbcClientStore emptyClientStore() {
    empty();
    return new JdbcClientStore(JdbcClient.create(dataSource()));
  }

  private static String setting(String name) {
    String property = System.getProperty("strata.test.postgres." + name);
    String variable = "STRATA_TEST_POSTGRES_" + name.toUpperCase(Locale.ROOT);
    return property != null ? property : System.getenv(variable);
  }
}
