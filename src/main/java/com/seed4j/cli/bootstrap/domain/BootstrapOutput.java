package com.seed4j.cli.bootstrap.domain;

public interface BootstrapOutput {
  void runtimeConfigurationError(String message);

  void unsupportedRuntimeMode(ConfiguredRuntimeMode mode);
}
