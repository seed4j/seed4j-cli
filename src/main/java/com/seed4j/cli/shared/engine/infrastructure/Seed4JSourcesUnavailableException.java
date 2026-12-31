package com.seed4j.cli.shared.engine.infrastructure;

import java.util.Optional;

/**
 * The module sources can't be loaded: its message is the diagnostic shown to the user.
 */
public final class Seed4JSourcesUnavailableException extends RuntimeException {

  private static final String HINT = "Check seed4j.sources in ~/.config/seed4j-cli/config.yml, or run seed4j sources.";

  public Seed4JSourcesUnavailableException(Throwable cause) {
    super(message(Optional.ofNullable(cause.getMessage()).orElseGet(cause::toString)), cause);
  }

  public Seed4JSourcesUnavailableException(String reason) {
    super(message(reason));
  }

  private static String message(String reason) {
    return "Seed4J module sources unavailable: " + reason + System.lineSeparator() + HINT;
  }
}
