package com.seed4j.cli.shared.engine.infrastructure;

import com.seed4j.cli.shared.error.domain.Assert;
import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JEngine;
import com.seed4j.engine.Seed4JSourceException;
import com.seed4j.engine.Seed4JSourcesResolution;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The Seed4J engine, built from the configured module sources on first use: a failure is kept and given back to every
 * caller, so that the commands not needing the modules keep working.
 */
public class LazySeed4JEngine implements AutoCloseable {

  private final Seed4JEngineProperties properties;
  private @Nullable Seed4JEngine engine;
  private @Nullable Seed4JSourcesUnavailableException failure;

  LazySeed4JEngine(Seed4JEngineProperties properties) {
    Assert.notNull("properties", properties);

    this.properties = properties;
  }

  public synchronized Seed4JEngine engine() {
    if (failure != null) {
      throw failure;
    }

    if (engine == null) {
      engine = build();
    }

    return engine;
  }

  private Seed4JEngine build() {
    try {
      Seed4JEngine.Seed4JEngineBuilder builder = Seed4JEngine.builder().hiddenModules(properties.hiddenModules());

      if (!properties.sourcesFromClasspath()) {
        builder.sources(properties.declaredSources()).sourcesResolution(properties.resolution());
      }

      return builder.build();
    } catch (Seed4JSourcesUnavailableException e) {
      failure = e;
      throw e;
    } catch (Seed4JSourceException e) {
      failure = new Seed4JSourcesUnavailableException(e);
      throw failure;
    }
  }

  public Optional<Seed4JSourcesUnavailableException> unavailability() {
    try {
      engine();
      return Optional.empty();
    } catch (Seed4JSourcesUnavailableException e) {
      return Optional.of(e);
    }
  }

  public List<Seed4JDeclaredSource> declaredSources() {
    if (properties.sourcesFromClasspath()) {
      return List.of();
    }

    return properties.declaredSources();
  }

  public Seed4JSourcesResolution resolution() {
    return properties.resolution();
  }

  @Override
  public synchronized void close() {
    if (engine != null) {
      engine.close();
    }
  }
}
