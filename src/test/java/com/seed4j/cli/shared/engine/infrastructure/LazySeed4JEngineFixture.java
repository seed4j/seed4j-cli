package com.seed4j.cli.shared.engine.infrastructure;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.seed4j.engine.Seed4JEngine;

public final class LazySeed4JEngineFixture {

  private LazySeed4JEngineFixture() {}

  public static LazySeed4JEngine lazyEngine(Seed4JEngine engine) {
    LazySeed4JEngine lazyEngine = mock(LazySeed4JEngine.class);
    when(lazyEngine.engine()).thenReturn(engine);

    return lazyEngine;
  }
}
