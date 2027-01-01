package com.seed4j.cli.bootstrap.infrastructure.primary;

import static com.seed4j.cli.bootstrap.infrastructure.primary.PreSpringBootstrapTestSupport.launchCapturingOutput;

import com.seed4j.cli.bootstrap.application.PreSpringBootstrapApplicationService;
import com.seed4j.cli.bootstrap.domain.LocalCliRunner;
import com.seed4j.cli.bootstrap.domain.Seed4JCliArguments;
import com.seed4j.cli.bootstrap.domain.Seed4JCliHome;
import com.seed4j.cli.bootstrap.infrastructure.primary.PreSpringBootstrapTestSupport.CliLaunchResult;
import com.seed4j.cli.bootstrap.infrastructure.secondary.FileSystemRuntimeModeConfigurationReader;
import com.seed4j.cli.bootstrap.infrastructure.secondary.SystemErrBootstrapOutput;
import java.nio.file.Path;
import java.util.List;

final class PrimaryBootstrapFixture {

  private final RecordingLocalCliRunner localCliRunner;
  private final PreSpringBootstrapRunner runner;

  PrimaryBootstrapFixture(Path userHome) {
    Seed4JCliHome cliHome = new Seed4JCliHome(userHome);
    localCliRunner = new RecordingLocalCliRunner();
    runner = new PreSpringBootstrapRunner(
      new PreSpringBootstrapApplicationService(
        new FileSystemRuntimeModeConfigurationReader(cliHome),
        localCliRunner,
        new SystemErrBootstrapOutput()
      )
    );
  }

  CliLaunchResult launch(String... arguments) {
    return launchCapturingOutput(runner, arguments);
  }

  List<String> localRunArguments() {
    return localCliRunner.arguments();
  }

  void localRunReturns(int exitCode) {
    localCliRunner.returns(exitCode);
  }

  private static final class RecordingLocalCliRunner implements LocalCliRunner {

    private List<String> arguments = List.of();
    private int exitCode;

    @Override
    public int run(Seed4JCliArguments arguments) {
      this.arguments = arguments.asList();
      return exitCode;
    }

    private List<String> arguments() {
      return arguments;
    }

    private void returns(int exitCode) {
      this.exitCode = exitCode;
    }
  }
}
