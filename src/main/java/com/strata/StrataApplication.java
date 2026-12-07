package com.strata;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring Boot entry point for the Strata evidence and consensus service.
 *
 * <p>Starts the embedded web server and loads controllers, services, stores, and the bearer-token
 * filter from the {@code com.strata} package. Scheduling runs the idempotency receipt purge.
 */
@SpringBootApplication
@EnableScheduling
public class StrataApplication {

  /** Boots the service with the given command-line arguments. */
  public static void main(String[] args) {
    SpringApplication.run(StrataApplication.class, args);
  }
}
