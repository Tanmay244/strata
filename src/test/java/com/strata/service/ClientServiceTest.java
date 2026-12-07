package com.strata.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.strata.common.InvalidRequestException;
import com.strata.dto.RegisterClientRequest;
import com.strata.dto.RegisterClientResponse;
import com.strata.model.Client;
import com.strata.store.InMemoryClientStore;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests ClientService with the real in-memory store (a class-level test of service plus store).
 *
 * <p>AI-generated (Claude Code). Partitions for {@code name}: N1 null or blank (invalid), N2 one
 * character (valid, lower boundary), N3 exactly 100 characters (valid, upper boundary), N4 101
 * characters (invalid, above boundary), N5 surrounding whitespace (trimmed). Partitions for {@code
 * authenticate(token)}: T1 known token, T2 unknown token, T3 null or blank token.
 */
class ClientServiceTest {

  private InMemoryClientStore store;
  private ClientService service;

  @BeforeEach
  void setUp() {
    store = new InMemoryClientStore();
    service = new ClientService(store);
  }

  @Test
  void registersClientAndReturnsIdAndToken() {
    RegisterClientResponse response = service.register(new RegisterClientRequest("alice-laptop"));

    assertEquals("cli-1", response.clientId());
    assertEquals("alice-laptop", response.name());
    assertNotNull(response.createdAt());
    assertEquals(43, response.token().length());
  }

  @Test
  void storesOnlyTheTokenHash() {
    RegisterClientResponse response = service.register(new RegisterClientRequest("alice"));

    Optional<Client> byRawToken = store.findByTokenHash(response.token());
    Optional<Client> byHash = store.findByTokenHash(ClientService.hash(response.token()));

    assertTrue(byRawToken.isEmpty());
    assertTrue(byHash.isPresent());
    assertNotEquals(response.token(), byHash.get().tokenHash());
  }

  @Test
  void eachRegistrationGetsItsOwnIdAndToken() {
    RegisterClientResponse first = service.register(new RegisterClientRequest("alice"));
    RegisterClientResponse second = service.register(new RegisterClientRequest("alice"));

    assertNotEquals(first.clientId(), second.clientId());
    assertNotEquals(first.token(), second.token());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "\t", "   "})
  void rejectsMissingOrBlankName(String name) {
    assertThrows(
        InvalidRequestException.class, () -> service.register(new RegisterClientRequest(name)));
  }

  @Test
  void rejectsNullBody() {
    assertThrows(InvalidRequestException.class, () -> service.register(null));
  }

  @Test
  void acceptsOneCharacterName() {
    assertEquals("a", service.register(new RegisterClientRequest("a")).name());
  }

  @Test
  void acceptsNameAtUpperBoundary() {
    String name = "a".repeat(ClientService.MAX_NAME_LENGTH);

    assertEquals(name, service.register(new RegisterClientRequest(name)).name());
  }

  @Test
  void rejectsNameAboveUpperBoundary() {
    String name = "a".repeat(ClientService.MAX_NAME_LENGTH + 1);

    assertThrows(
        InvalidRequestException.class, () -> service.register(new RegisterClientRequest(name)));
  }

  @Test
  void trimsSurroundingWhitespaceBeforeMeasuringLength() {
    String padded = "  " + "a".repeat(ClientService.MAX_NAME_LENGTH) + "  ";

    assertEquals(
        ClientService.MAX_NAME_LENGTH,
        service.register(new RegisterClientRequest(padded)).name().length());
  }

  @Test
  void authenticatesKnownToken() {
    RegisterClientResponse alice = service.register(new RegisterClientRequest("alice"));
    RegisterClientResponse daniel = service.register(new RegisterClientRequest("daniel"));

    assertEquals(Optional.of("cli-1"), service.authenticate(alice.token()));
    assertEquals(Optional.of("cli-2"), service.authenticate(daniel.token()));
  }

  @Test
  void doesNotAuthenticateUnknownToken() {
    service.register(new RegisterClientRequest("alice"));

    assertTrue(service.authenticate("not-a-real-token").isEmpty());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "   "})
  void doesNotAuthenticateMissingOrBlankToken(String token) {
    assertTrue(service.authenticate(token).isEmpty());
  }
}
