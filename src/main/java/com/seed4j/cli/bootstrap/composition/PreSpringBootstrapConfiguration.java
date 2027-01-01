package com.seed4j.cli.bootstrap.composition;

import com.seed4j.cli.Seed4JCliApp;
import com.seed4j.cli.bootstrap.application.PreSpringBootstrapApplicationService;
import com.seed4j.cli.bootstrap.domain.Seed4JCliHome;
import com.seed4j.cli.bootstrap.infrastructure.primary.PreSpringBootstrapRunner;
import com.seed4j.cli.bootstrap.infrastructure.secondary.FileSystemRuntimeModeConfigurationReader;
import com.seed4j.cli.bootstrap.infrastructure.secondary.SpringBootLocalCliRunner;
import com.seed4j.cli.bootstrap.infrastructure.secondary.SystemErrBootstrapOutput;
import com.seed4j.cli.shared.error.domain.Assert;
import com.seed4j.cli.shared.generation.domain.ExcludeFromGeneratedCodeCoverage;

public final class PreSpringBootstrapConfiguration {

  private PreSpringBootstrapConfiguration() {}

  @ExcludeFromGeneratedCodeCoverage(reason = "Production bootstrap entry point reads the user home of the current process")
  public static PreSpringBootstrapRunner preSpringBootstrapRunner() {
    return preSpringBootstrapRunner(Seed4JCliHome.from(System.getProperty("user.home")));
  }

  static PreSpringBootstrapRunner preSpringBootstrapRunner(Seed4JCliHome cliHome) {
    Assert.notNull("cliHome", cliHome);
    return new PreSpringBootstrapRunner(
      new PreSpringBootstrapApplicationService(
        new FileSystemRuntimeModeConfigurationReader(cliHome),
        new SpringBootLocalCliRunner(Seed4JCliApp.class, cliHome),
        new SystemErrBootstrapOutput()
      )
    );
  }
}
