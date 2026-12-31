package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.command.domain.distribution.DistributionIdentity;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.command.domain.distribution.DistributionModuleSlug;
import com.seed4j.cli.command.domain.distribution.ReleaseChannel;
import com.seed4j.cli.command.domain.distribution.Seed4JDependencyCoordinate;
import com.seed4j.cli.command.domain.distribution.Seed4JModuleAvailability;
import com.seed4j.cli.command.domain.distribution.Seed4JUpstreamCommit;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

@UnitTest
class Seed4JVersionProviderTest {

  @Test
  void shouldPrintTheApiVersionOfAStableDistribution() {
    Seed4JVersionProvider provider = new Seed4JVersionProvider(
      "1.2.0",
      "3.0.0",
      "3.1.0",
      new DistributionMetadataApplicationService(DistributionMetadata::stable)
    );

    assertThat(provider.getVersion()).containsExactly(
      """
      Seed4J CLI v1.2.0
      Seed4J version: 3.0.0
      Seed4J API version: 3.1.0
      Runtime mode: standard"""
    );
  }

  @Test
  void shouldPrintTheApiVersionOfAnExperimentalDistribution() {
    Seed4JVersionProvider provider = new Seed4JVersionProvider(
      "3.0.0-experimental.1",
      "",
      "3.1.0",
      new DistributionMetadataApplicationService(Seed4JVersionProviderTest::experimental)
    );

    assertThat(provider.getVersion()).containsExactly(
      """
      Seed4J CLI v3.0.0-experimental.1
      Release channel: experimental
      Seed4J version: 3.0.1-main.20260907.055800.0123456789ab-SNAPSHOT
      Seed4J API version: 3.1.0
      Seed4J upstream commit: 0123456789abcdef0123456789abcdef01234567
      Runtime mode: standard"""
    );
  }

  @Test
  void shouldPrintAnUnknownApiVersion() {
    Seed4JVersionProvider provider = new Seed4JVersionProvider(
      "1.2.0",
      "3.0.0",
      " ",
      new DistributionMetadataApplicationService(DistributionMetadata::stable)
    );

    assertThat(provider.getVersion()[0]).contains("Seed4J API version: unknown");
  }

  private static DistributionMetadata experimental() {
    return new DistributionMetadata(
      new DistributionIdentity(
        ReleaseChannel.EXPERIMENTAL,
        Seed4JDependencyCoordinate.versioned("io.github.renanfranca", "seed4j-engine", "3.0.1-main.20260907.055800.0123456789ab-SNAPSHOT"),
        Optional.of(new Seed4JUpstreamCommit("0123456789abcdef0123456789abcdef01234567"))
      ),
      new Seed4JModuleAvailability(Set.of(new DistributionModuleSlug("seed4j-extension")))
    );
  }
}
