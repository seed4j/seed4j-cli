package com.seed4j.cli.shared.engine.infrastructure;

import com.seed4j.engine.Seed4JSourceException;

/**
 * The module sources can't be loaded: its message is the diagnostic shown to the user.
 */
public final class Seed4JSourcesUnavailableException extends RuntimeException {

  private static final String HINT = "Check seed4j.sources in ~/.config/seed4j-cli/config.yml, or run seed4j sources.";

  public Seed4JSourcesUnavailableException(Seed4JSourceException cause) {
    super(message(cause.getMessage()), cause);
  }

  public Seed4JSourcesUnavailableException(String reason) {
    super(message(reason));
  }

  private static String message(String reason) {
    return "Seed4J module sources unavailable: " + reason + System.lineSeparator() + HINT;
  }
}
