package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JSourcesUnavailableException;
import com.seed4j.cli.shared.engine.infrastructure.SourceVersionsReader;
import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JDeclaredSource.LocalSource;
import com.seed4j.engine.Seed4JDeclaredSource.MavenSource;
import com.seed4j.engine.Seed4JSourceVersions;
import com.seed4j.engine.Seed4JSourceVersions.LocalSourceVersions;
import com.seed4j.engine.Seed4JSourceVersions.MavenSourceVersions;
import com.seed4j.engine.Seed4JSourcesResolution;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@UnitTest
@ExtendWith(OutputCaptureExtension.class)
class SourcesCommandTest {

  private static final Path REPOSITORY = Path.of("target", "sources-command-repository").toAbsolutePath();
  private static final MavenSource CORE_MODULES = Seed4JDeclaredSource.coordinate("com.seed4j:seed4j-core-modules:3.0.0");
  private static final MavenSource EXTENSION = Seed4JDeclaredSource.coordinate("com.example:ext:1.0.0");
  private static final LocalSource LOCAL = Seed4JDeclaredSource.path(Path.of("/home/me/ext/target/classes"), List.of());

  @Test
  void shouldListTheSourcesWithTheirStatus(CapturedOutput output) {
    SourceVersionsReader reader = (sources, resolution) ->
      List.of(
        new MavenSourceVersions(CORE_MODULES, "3.1.0", "3.1.0"),
        new MavenSourceVersions(EXTENSION, "2.0.0", "1.0.0"),
        new LocalSourceVersions(LOCAL)
      );
    SourcesCommand command = new SourcesCommand(engine(List.of(CORE_MODULES, EXTENSION, LOCAL)), reader);

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(output.getOut().lines().toList()).containsExactly(
      "Source                          Declared  Latest compatible  Status",
      "com.seed4j:seed4j-core-modules  3.0.0     3.1.0              update available",
      "com.example:ext                 1.0.0     1.0.0              up to date (2.0.0 needs a newer Seed4J)",
      "/home/me/ext/target/classes     -         -                  local"
    );
  }

  @Test
  void shouldListASourceDeclaredTwice(CapturedOutput output) {
    SourceVersionsReader reader = (sources, resolution) ->
      List.of(new MavenSourceVersions(CORE_MODULES, "3.0.0", "3.0.0"), new MavenSourceVersions(CORE_MODULES, "3.0.0", "3.0.0"));
    SourcesCommand command = new SourcesCommand(engine(List.of(CORE_MODULES, CORE_MODULES)), reader);

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(
      output
        .getOut()
        .lines()
        .filter(line -> line.startsWith("com.seed4j:seed4j-core-modules"))
    ).hasSize(2);
  }

  @Test
  void shouldReportARepositoryFailure(CapturedOutput output) {
    MavenSource invalidVersion = Seed4JDeclaredSource.coordinate("com.example:ext:1.0.0)");
    SourcesCommand command = new SourcesCommand(engine(List.of(invalidVersion)), Seed4JSourceVersions::read);

    int exitCode = command.call();

    assertThat(exitCode).isEqualTo(1);
    assertThat(output.getOut()).isEmpty();
    assertThat(output.getErr()).startsWith("Cannot read the versions of the module sources: ").contains("com.example:ext:1.0.0)");
  }

  @Test
  void shouldLetAnUnexpectedFailureThrough() {
    SourceVersionsReader reader = (sources, resolution) -> {
      throw new IllegalStateException("bug");
    };
    SourcesCommand command = new SourcesCommand(engine(List.of(CORE_MODULES)), reader);

    assertThatThrownBy(command::call).isInstanceOf(IllegalStateException.class).hasMessage("bug");
  }

  @Test
  void shouldReportAnInvalidSourceEntry(CapturedOutput output) {
    LazySeed4JEngine engine = mock(LazySeed4JEngine.class);
    Seed4JSourcesUnavailableException failure = new Seed4JSourcesUnavailableException(
      "Source 1 must declare either a coordinate or a path"
    );
    when(engine.declaredSources()).thenThrow(failure);
    SourcesCommand command = new SourcesCommand(engine, (sources, resolution) -> List.of());

    int exitCode = command.call();

    assertThat(exitCode).isEqualTo(1);
    assertThat(output.getErr()).isEqualTo(failure.getMessage() + System.lineSeparator());
  }

  @Test
  void shouldBeNamedSources() {
    SourcesCommand command = new SourcesCommand(engine(List.of()), (sources, resolution) -> List.of());

    assertThat(command.name()).isEqualTo("sources");
    assertThat(command.spec().usageMessage().description()).containsExactly("List the module sources and their available updates");
  }

  private static LazySeed4JEngine engine(List<Seed4JDeclaredSource> sources) {
    LazySeed4JEngine engine = mock(LazySeed4JEngine.class);
    when(engine.declaredSources()).thenReturn(sources);
    when(engine.resolution()).thenReturn(Seed4JSourcesResolution.defaults().offline(true).localRepository(REPOSITORY));
    return engine;
  }
}
