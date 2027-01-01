package com.seed4j.cli.shared.engine.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.seed4j.api.resource.Seed4JModuleResource;
import com.seed4j.cli.UnitTest;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.HiddenResources;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.SourceProperties;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.SourcesResolutionProperties;
import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JEngine;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@UnitTest
class LazySeed4JEngineTest {

  @TempDir
  private Path folder;

  @Test
  void shouldBuildTheEngineFromTheClasspathSources() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(classpathProperties())) {
      assertThat(engine.engine().modules().stream().map(Seed4JModuleResource::slug).map(Object::toString)).contains("init");
      assertThat(engine.unavailability()).isEmpty();
    }
  }

  @Test
  void shouldBuildTheEngineOnce() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(classpathProperties())) {
      Seed4JEngine first = engine.engine();

      assertThat(engine.engine()).isSameAs(first);
    }
  }

  @Test
  void shouldRememberAFailure() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(declaredProperties("not-a-coordinate"))) {
      Seed4JSourcesUnavailableException failure = engine.unavailability().orElseThrow();

      assertThat(failure).hasMessageStartingWith("Seed4J module sources unavailable: ");
      assertThatThrownBy(engine::engine).isSameAs(failure);
      assertThatThrownBy(engine::engine).isSameAs(failure);
    }
  }

  @Test
  void shouldReportAnUnresolvableSource() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(declaredProperties("com.example:missing:1.0.0"))) {
      assertThatThrownBy(engine::engine)
        .isExactlyInstanceOf(Seed4JSourcesUnavailableException.class)
        .hasMessageContaining("com.example:missing:1.0.0")
        .hasMessageEndingWith("Check seed4j.sources in ~/.config/seed4j-cli/config.yml, or run seed4j sources.");
    }
  }

  @Test
  void shouldGiveTheDeclaredSourcesWithoutBuilding() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(declaredProperties("com.example:missing:1.0.0"))) {
      assertThat(engine.declaredSources()).containsExactly(Seed4JDeclaredSource.coordinate("com.example:missing:1.0.0"));
      assertThat(engine.resolution().offline()).isTrue();
    }
  }

  @Test
  void shouldNotDeclareSourcesWhenUsingTheClasspath() {
    try (LazySeed4JEngine engine = new LazySeed4JEngine(classpathProperties())) {
      assertThat(engine.declaredSources()).isEmpty();
    }
  }

  @Test
  void shouldReleaseTheSourcesOnClose() throws IOException {
    Path modulesJar = Files.copy(coreModulesJar(), folder.resolve("seed4j-core-modules.jar"));
    LazySeed4JEngine engine = new LazySeed4JEngine(
      new Seed4JEngineProperties(
        new HiddenResources(List.of(), List.of()),
        List.of(new SourceProperties(null, modulesJar.toString(), List.of())),
        false,
        resolution()
      )
    );
    assertThat(engine.engine().modules().stream().map(Seed4JModuleResource::slug).map(Object::toString)).contains("init");
    assertThat(openDescriptors(modulesJar)).isPositive();

    engine.close();

    assertThat(openDescriptors(modulesJar)).isZero();
  }

  private static Path coreModulesJar() {
    return Stream.of(System.getProperty("java.class.path").split(File.pathSeparator))
      .map(Path::of)
      .filter(entry -> entry.getFileName().toString().startsWith("seed4j-core-modules-"))
      .findFirst()
      .orElseThrow();
  }

  private static long openDescriptors(Path file) throws IOException {
    try (Stream<Path> descriptors = Files.list(Path.of("/proc/self/fd"))) {
      return descriptors.filter(descriptor -> pointsTo(descriptor, file)).count();
    }
  }

  private static boolean pointsTo(Path descriptor, Path file) {
    try {
      return Files.readSymbolicLink(descriptor).equals(file);
    } catch (IOException e) {
      return false;
    }
  }

  private Seed4JEngineProperties classpathProperties() {
    return new Seed4JEngineProperties(new HiddenResources(List.of(), List.of()), List.of(), true, resolution());
  }

  private Seed4JEngineProperties declaredProperties(String coordinate) {
    return new Seed4JEngineProperties(
      new HiddenResources(List.of(), List.of()),
      List.of(new SourceProperties(coordinate, null, List.of())),
      false,
      resolution()
    );
  }

  private SourcesResolutionProperties resolution() {
    return new SourcesResolutionProperties(null, folder.resolve("repository").toString(), true, folder.resolve("cache").toString(), null);
  }
}
