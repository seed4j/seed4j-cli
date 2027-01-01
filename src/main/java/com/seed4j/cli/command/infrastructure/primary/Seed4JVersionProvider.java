package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.command.domain.distribution.DependencyVersion;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.command.domain.distribution.Seed4JUpstreamCommit;
import com.seed4j.engine.Seed4JEngine;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import picocli.CommandLine.IVersionProvider;

@Component
class Seed4JVersionProvider implements IVersionProvider {

  private static final String UNKNOWN_VERSION = "unknown";

  private final String projectCliVersion;
  private final String projectSeed4JEngineVersion;
  private final DistributionMetadataApplicationService distribution;

  Seed4JVersionProvider(
    @Value("${project.version:}") String projectCliVersion,
    @Value("${project.seed4j-engine-version:}") String projectSeed4JEngineVersion,
    DistributionMetadataApplicationService distribution
  ) {
    this.projectCliVersion = projectCliVersion;
    this.projectSeed4JEngineVersion = projectSeed4JEngineVersion;
    this.distribution = distribution;
  }

  @Override
  public String[] getVersion() {
    return new String[] { versionOutput() };
  }

  private String versionOutput() {
    String resolvedCliVersion = resolvedVersion(projectCliVersion, UNKNOWN_VERSION);
    DistributionMetadata metadata = distribution.metadata();
    String resolvedEngineVersion = metadata
      .identity()
      .dependencyCoordinate()
      .version()
      .map(DependencyVersion::value)
      .orElseGet(() -> resolvedVersion(projectSeed4JEngineVersion, resolvedCliVersion));
    String apiVersion = Seed4JEngine.apiVersion();
    if (metadata.identity().channel().experimental()) {
      return experimentalVersionOutput(resolvedCliVersion, resolvedEngineVersion, apiVersion, metadata);
    }

    return """
    Seed4J CLI v%s
    Seed4J engine: v%s
    Seed4J API: v%s
    Runtime mode: standard""".formatted(resolvedCliVersion, resolvedEngineVersion, apiVersion);
  }

  private static String experimentalVersionOutput(
    String cliVersion,
    String engineVersion,
    String apiVersion,
    DistributionMetadata metadata
  ) {
    return """
    Seed4J CLI v%s
    Release channel: experimental
    Seed4J engine: v%s
    Seed4J API: v%s
    Seed4J upstream commit: %s
    Runtime mode: standard""".formatted(
      cliVersion,
      engineVersion,
      apiVersion,
      metadata.identity().upstreamCommit().map(Seed4JUpstreamCommit::value).orElse(UNKNOWN_VERSION)
    );
  }

  private static String resolvedVersion(String primaryValue, String defaultValue) {
    return nonBlank(primaryValue).orElse(defaultValue);
  }

  private static Optional<String> nonBlank(String candidateValue) {
    return Optional.ofNullable(candidateValue)
      .map(String::trim)
      .filter(value -> !value.isEmpty());
  }
}
