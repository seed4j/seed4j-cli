package com.seed4j.cli.shared.engine.infrastructure;

import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JSourceException;
import com.seed4j.engine.Seed4JSourcesResolution;
import com.seed4j.engine.catalog.Seed4JHiddenModules;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("seed4j")
record Seed4JEngineProperties(
  @DefaultValue HiddenResources hiddenResources,
  @DefaultValue List<SourceProperties> sources,
  boolean sourcesFromClasspath,
  @DefaultValue SourcesResolutionProperties sourcesResolution
) {
  Seed4JHiddenModules hiddenModules() {
    return hiddenResources.modules;
  }

  List<Seed4JDeclaredSource> declaredSources() {
    return IntStream.range(0, sources.size())
      .mapToObj(index -> sources.get(index).declared(index + 1))
      .toList();
  }

  Seed4JSourcesResolution resolution() {
    return sourcesResolution.resolution();
  }

  static final class HiddenResources {

    private final Seed4JHiddenModules modules;

    HiddenResources(@DefaultValue List<String> slugs, @DefaultValue List<String> tags) {
      modules = new Seed4JHiddenModules(slugs, tags);
    }
  }

  record SourceProperties(@Nullable String coordinate, @Nullable String path, @DefaultValue List<String> dependencies) {
    private Seed4JDeclaredSource declared(int position) {
      if (coordinate != null && path == null) {
        return coordinate(coordinate);
      }

      if (path != null && coordinate == null) {
        return Seed4JDeclaredSource.path(absolute(path), dependencies.stream().map(SourceProperties::absolute).toList());
      }

      throw new Seed4JSourcesUnavailableException("Source " + position + " must declare either a coordinate or a path");
    }

    private static Seed4JDeclaredSource coordinate(String coordinate) {
      try {
        return Seed4JDeclaredSource.coordinate(coordinate);
      } catch (Seed4JSourceException e) {
        throw new Seed4JSourcesUnavailableException(e);
      }
    }

    private static Path absolute(String path) {
      return Path.of(path).toAbsolutePath();
    }
  }

  record SourcesResolutionProperties(
    @Nullable String settings,
    @Nullable String localRepository,
    boolean offline,
    @Nullable String cacheFolder,
    @Nullable Duration snapshotsRefresh
  ) {
    private Seed4JSourcesResolution resolution() {
      Seed4JSourcesResolution resolution = Seed4JSourcesResolution.defaults().offline(offline);

      if (settings != null) {
        resolution = resolution.settings(Path.of(settings));
      }

      if (localRepository != null) {
        resolution = resolution.localRepository(Path.of(localRepository));
      }

      if (cacheFolder != null) {
        resolution = resolution.cacheFolder(Path.of(cacheFolder));
      }

      if (snapshotsRefresh != null) {
        resolution = resolution.snapshotsRefresh(snapshotsRefresh);
      }

      return resolution;
    }
  }
}
