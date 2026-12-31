package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.IntegrationTest;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.cli.shared.engine.infrastructure.SourceVersionsReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class SourcesCommandCliTest {

  @Autowired
  private LazySeed4JEngine engine;

  @Autowired
  private SourceVersionsReader reader;

  @DynamicPropertySource
  static void unresolvableSource(DynamicPropertyRegistry registry) {
    registry.add("seed4j.sources-from-classpath", () -> "false");
    registry.add("seed4j.sources[0].coordinate", () -> "com.example:missing-modules:1.2.3");
    registry.add("seed4j.sources-resolution.offline", () -> "true");
    registry.add("seed4j.sources-resolution.local-repository", () -> emptyDirectory("empty-repository"));
    registry.add("seed4j.sources-resolution.cache-folder", () -> emptyDirectory("cache"));
  }

  @Test
  void shouldWorkWhenTheEngineCannotBuild(CapturedOutput output) {
    assertThat(engine.unavailability()).isPresent();

    int exitCode = new SourcesCommand(engine, reader).call();

    assertThat(exitCode).isZero();
    assertThat(output.getOut()).containsPattern("(?m)^com\\.example:missing-modules +1\\.2\\.3 +1\\.2\\.3 +up to date$");
  }

  private static String emptyDirectory(String name) {
    try {
      return Files.createTempDirectory(name).toString();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
