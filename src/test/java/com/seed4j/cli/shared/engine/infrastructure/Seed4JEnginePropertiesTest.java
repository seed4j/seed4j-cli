package com.seed4j.cli.shared.engine.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.HiddenResources;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.SourceProperties;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JEngineProperties.SourcesResolutionProperties;
import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JSourcesResolution;
import com.seed4j.engine.catalog.Seed4JHiddenModules;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

@UnitTest
class Seed4JEnginePropertiesTest {

  @Test
  void shouldDeclareACoordinateSource() {
    Seed4JEngineProperties properties = properties(List.of(new SourceProperties("com.example:ext:1.0.0", null, List.of())));

    assertThat(properties.declaredSources()).containsExactly(Seed4JDeclaredSource.coordinate("com.example:ext:1.0.0"));
  }

  @Test
  void shouldDeclareAPathSourceWithAbsolutePaths() {
    Seed4JEngineProperties properties = properties(List.of(new SourceProperties(null, "ext/classes", List.of("lib.jar"))));

    assertThat(properties.declaredSources()).containsExactly(
      Seed4JDeclaredSource.path(Path.of("ext/classes").toAbsolutePath(), List.of(Path.of("lib.jar").toAbsolutePath()))
    );
  }

  @Test
  void shouldRejectASourceWithCoordinateAndPath() {
    Seed4JEngineProperties properties = properties(List.of(new SourceProperties("com.example:ext:1.0.0", "ext/classes", List.of())));

    assertThatThrownBy(properties::declaredSources)
      .isExactlyInstanceOf(Seed4JSourcesUnavailableException.class)
      .hasMessageContaining("Source 1 must declare either a coordinate or a path");
  }

  @Test
  void shouldRejectASourceWithoutCoordinateNorPath() {
    Seed4JEngineProperties properties = properties(
      List.of(new SourceProperties("com.example:ext:1.0.0", null, List.of()), new SourceProperties(null, null, List.of()))
    );

    assertThatThrownBy(properties::declaredSources)
      .isExactlyInstanceOf(Seed4JSourcesUnavailableException.class)
      .hasMessageContaining("Source 2 must declare either a coordinate or a path");
  }

  @Test
  void shouldRejectAMalformedCoordinate() {
    Seed4JEngineProperties properties = properties(List.of(new SourceProperties("not-a-coordinate", null, List.of())));

    assertThatThrownBy(properties::declaredSources)
      .isExactlyInstanceOf(Seed4JSourcesUnavailableException.class)
      .hasMessageStartingWith("Seed4J module sources unavailable: ")
      .hasMessageContaining("not-a-coordinate");
  }

  @Test
  void shouldApplyTheSourcesResolution() {
    Seed4JEngineProperties properties = new Seed4JEngineProperties(
      new HiddenResources(List.of(), List.of()),
      List.of(),
      false,
      new SourcesResolutionProperties("settings.xml", "repository", true, "cache", Duration.ofHours(2))
    );

    assertThat(properties.resolution()).isEqualTo(
      Seed4JSourcesResolution.defaults()
        .offline(true)
        .settings(Path.of("settings.xml"))
        .localRepository(Path.of("repository"))
        .cacheFolder(Path.of("cache"))
        .snapshotsRefresh(Duration.ofHours(2))
    );
  }

  @Test
  void shouldHideModules() {
    Seed4JEngineProperties properties = new Seed4JEngineProperties(
      new HiddenResources(List.of("init"), List.of("client")),
      List.of(),
      false,
      new SourcesResolutionProperties(null, null, false, null, null)
    );

    assertThat(properties.hiddenModules()).isEqualTo(new Seed4JHiddenModules(List.of("init"), List.of("client")));
  }

  private static Seed4JEngineProperties properties(List<SourceProperties> sources) {
    return new Seed4JEngineProperties(
      new HiddenResources(List.of(), List.of()),
      sources,
      false,
      new SourcesResolutionProperties(null, null, false, null, null)
    );
  }
}
