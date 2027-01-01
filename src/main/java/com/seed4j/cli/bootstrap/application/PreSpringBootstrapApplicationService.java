package com.seed4j.cli.bootstrap.application;

import com.seed4j.cli.bootstrap.domain.BootstrapOutput;
import com.seed4j.cli.bootstrap.domain.ConfiguredRuntimeMode;
import com.seed4j.cli.bootstrap.domain.InvalidRuntimeConfigurationException;
import com.seed4j.cli.bootstrap.domain.LocalCliRunner;
import com.seed4j.cli.bootstrap.domain.RuntimeModeConfigurationReader;
import com.seed4j.cli.bootstrap.domain.Seed4JCliArguments;
import com.seed4j.cli.shared.error.domain.Assert;

public class PreSpringBootstrapApplicationService {

  private final RuntimeModeConfigurationReader runtimeModeConfigurationReader;
  private final LocalCliRunner localCliRunner;
  private final BootstrapOutput bootstrapOutput;

  public PreSpringBootstrapApplicationService(
    RuntimeModeConfigurationReader runtimeModeConfigurationReader,
    LocalCliRunner localCliRunner,
    BootstrapOutput bootstrapOutput
  ) {
    Assert.notNull("runtimeModeConfigurationReader", runtimeModeConfigurationReader);
    Assert.notNull("localCliRunner", localCliRunner);
    Assert.notNull("bootstrapOutput", bootstrapOutput);
    this.runtimeModeConfigurationReader = runtimeModeConfigurationReader;
    this.localCliRunner = localCliRunner;
    this.bootstrapOutput = bootstrapOutput;
  }

  public int exitCodeFor(Seed4JCliArguments arguments) {
    Assert.notNull("arguments", arguments);
    try {
      ConfiguredRuntimeMode configuredMode = runtimeModeConfigurationReader.configuredMode();
      if (configuredMode.support().unsupported()) {
        bootstrapOutput.unsupportedRuntimeMode(configuredMode);
        return 1;
      }

      return localCliRunner.run(arguments);
    } catch (InvalidRuntimeConfigurationException exception) {
      bootstrapOutput.runtimeConfigurationError(exception.getMessage());
      return 1;
    }
  }
}
