package com.strata;

/**
 * Client ids for tests that call services directly. {@link #OWNER} creates the analyses a test
 * works on; {@link #OTHER} is a second registered client used to check isolation. AI-generated
 * (Claude Code).
 */
public final class TestClients {

  /** Request attribute the token filter sets; controller tests set it directly. */
  public static final String CLIENT_ATTRIBUTE = "strata.clientId";

  /** The client that owns the analyses in a test. */
  public static final String OWNER = "cli-owner";

  /** A different client, which must never reach the owner's analyses. */
  public static final String OTHER = "cli-other";

  private TestClients() {}
}
