package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.shared.engine.infrastructure.Seed4JSourcesUnavailableException;
import com.seed4j.cli.shared.error.domain.Assert;
import java.util.concurrent.Callable;
import picocli.CommandLine.Model.CommandSpec;

final class UnavailableModuleCommand implements Seed4JCommand, Callable<Integer> {

  private static final int UNAVAILABLE = 1;

  private final String name;
  private final Seed4JSourcesUnavailableException cause;

  UnavailableModuleCommand(String name, Seed4JSourcesUnavailableException cause) {
    Assert.notBlank("name", name);
    Assert.notNull("cause", cause);

    this.name = name;
    this.cause = cause;
  }

  @Override
  public CommandSpec spec() {
    CommandSpec spec = CommandSpec.wrapWithoutInspection(this).name(name);
    spec.parser().unmatchedArgumentsAllowed(true);
    spec.usageMessage().description("Unavailable: the module sources cannot be loaded");

    return spec;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public Integer call() {
    System.err.println(cause.getMessage());

    return UNAVAILABLE;
  }
}
