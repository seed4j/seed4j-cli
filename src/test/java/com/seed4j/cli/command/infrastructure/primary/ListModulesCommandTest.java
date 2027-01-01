package com.seed4j.cli.command.infrastructure.primary;

import static com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngineFixture.lazyEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.seed4j.api.Seed4JModuleFactory;
import com.seed4j.api.resource.Seed4JModuleOrganization;
import com.seed4j.api.resource.Seed4JModuleRank;
import com.seed4j.api.resource.Seed4JModuleResource;
import com.seed4j.api.resource.Seed4JModuleSlugFactory;
import com.seed4j.cli.UnitTest;
import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.command.domain.distribution.DistributionIdentity;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.command.domain.distribution.DistributionModuleSlug;
import com.seed4j.cli.command.domain.distribution.ReleaseChannel;
import com.seed4j.cli.command.domain.distribution.Seed4JDependencyCoordinate;
import com.seed4j.cli.command.domain.distribution.Seed4JModuleAvailability;
import com.seed4j.cli.command.domain.distribution.Seed4JUpstreamCommit;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.engine.Seed4JEngine;
import com.seed4j.engine.catalog.Seed4JHiddenModules;
import com.seed4j.engine.catalog.Seed4JModulesResources;
import com.seed4j.engine.source.Seed4JModuleSourceId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
@UnitTest
class ListModulesCommandTest {

  @Test
  void shouldDescribeListCommandAsListingDependencies() {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    ListModulesCommand command = new ListModulesCommand(modules, stableDistribution());

    String[] description = command.spec().usageMessage().description();

    assertThat(description).containsExactly("List available seed4j modules and their dependencies");
  }

  @Test
  void shouldRenderWrappedDependenciesAsExactAlignedLinesInAlphabeticalModuleOrder(CapturedOutput output) {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    Seed4JModulesResources resources = resourcesWithDependencyWrappingBoundaries();
    when(seed4JEngine.modules()).thenReturn(resources);
    ListModulesCommand command = new ListModulesCommand(modules, stableDistribution());
    List<String> expectedLines = List.of(
      "Available seed4j modules (3):",
      "  %-7s  %-60s  %-11s  %s".formatted("Module", "Dependencies", "Description", "Source"),
      "  %-7s  %-60s  %-11s  %s".formatted("alpha", "module:" + "a".repeat(53), "Alpha", "test-source"),
      "  %-7s  %-60s  ".formatted("", "a".repeat(51) + " (hidden)"),
      "  %-7s  %-60s  ".formatted("", "module:" + "b".repeat(53)),
      "  %-7s  %-60s  ".formatted("", "b".repeat(51) + " (hidden)"),
      "  %-7s  %-60s  %-11s  %s".formatted("bravo", "module:" + "c".repeat(53), "Bravo", "test-source"),
      "  %-7s  %-60s  ".formatted("", "c".repeat(60)),
      "  %-7s  %-60s  ".formatted("", "c".repeat(51) + " (hidden)"),
      "  %-7s  %-60s  %-11s  %s".formatted(
        "charlie",
        "module:" + "d".repeat(13) + " (hidden), module:" + "e".repeat(13) + " (hidden)",
        "Charlie",
        "test-source"
      )
    );

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(output.getOut().lines()).containsExactlyElementsOf(expectedLines);
  }

  @Test
  void shouldAppendHiddenMarkerToModuleDependencyNotVisibleInResources(CapturedOutput output) {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    Seed4JModulesResources resources = resourcesWithHiddenModuleDependency();
    when(seed4JEngine.modules()).thenReturn(resources);
    ListModulesCommand command = new ListModulesCommand(modules, stableDistribution());

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(output).containsPattern(
      "(?m)^\\s{2}visible-module\\s{2,}module:missing-module \\(hidden\\)\\s{2,}Visible module\\s{2,}test-source$"
    );
  }

  @Test
  void shouldRenderDescriptionsAndOrdinaryTokenForVisibleModuleDependency(CapturedOutput output) {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    Seed4JModulesResources resources = resourcesWithVisibleModuleDependency();
    when(seed4JEngine.modules()).thenReturn(resources);
    ListModulesCommand command = new ListModulesCommand(modules, stableDistribution());

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(output.getOut())
      .containsPattern("(?m)^  consumer +module:provider +Consumer description +test-source$")
      .containsPattern("(?m)^  provider +- +Provider description +test-source$");
  }

  @Test
  void shouldOmitUnavailableModuleFromExperimentalList(CapturedOutput output) {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    Seed4JHiddenModules hiddenModules = new Seed4JHiddenModules(List.of(), List.of());
    when(seed4JEngine.modules()).thenReturn(
      new Seed4JModulesResources(
        List.of(
          module(TestModuleSlug.VISIBLE_MODULE, "Visible module", Seed4JModuleOrganization.builder().build()),
          module(TestModuleSlug.SEED4J_EXTENSION, "Generate extension", Seed4JModuleOrganization.builder().build())
        ),
        hiddenModules
      )
    );
    ListModulesCommand command = new ListModulesCommand(modules, experimentalDistribution());

    int exitCode = command.call();

    assertThat(exitCode).isZero();
    assertThat(output.getOut()).contains("Available seed4j modules (1):").contains("visible-module").doesNotContain("seed4j-extension");
  }

  private static DistributionMetadataApplicationService experimentalDistribution() {
    DistributionMetadata metadata = new DistributionMetadata(
      new DistributionIdentity(
        ReleaseChannel.EXPERIMENTAL,
        Seed4JDependencyCoordinate.versioned("io.github.renanfranca", "seed4j-engine", "snapshot-version"),
        Optional.of(new Seed4JUpstreamCommit("0123456789abcdef0123456789abcdef01234567"))
      ),
      new Seed4JModuleAvailability(Set.of(new DistributionModuleSlug("seed4j-extension")))
    );
    return new DistributionMetadataApplicationService(() -> metadata);
  }

  private static DistributionMetadataApplicationService stableDistribution() {
    return new DistributionMetadataApplicationService(DistributionMetadata::stable);
  }

  private static Seed4JModulesResources resourcesWithDependencyWrappingBoundaries() {
    Seed4JModuleResource alpha = module(
      WrapModuleSlug.ALPHA,
      "Alpha",
      Seed4JModuleOrganization.builder()
        .addDependency(WrapModuleSlug.ALPHA_FIRST_LONG_DEPENDENCY)
        .addDependency(WrapModuleSlug.ALPHA_SECOND_LONG_DEPENDENCY)
        .build()
    );
    Seed4JModuleResource bravo = module(
      WrapModuleSlug.BRAVO,
      "Bravo",
      Seed4JModuleOrganization.builder().addDependency(WrapModuleSlug.BRAVO_MULTICHUNK_DEPENDENCY).build()
    );
    Seed4JModuleResource charlie = module(
      WrapModuleSlug.CHARLIE,
      "Charlie",
      Seed4JModuleOrganization.builder()
        .addDependency(WrapModuleSlug.CHARLIE_FIRST_EXACT_WIDTH_DEPENDENCY)
        .addDependency(WrapModuleSlug.CHARLIE_SECOND_EXACT_WIDTH_DEPENDENCY)
        .build()
    );

    return resources(charlie, bravo, alpha);
  }

  private static Seed4JModulesResources resourcesWithHiddenModuleDependency() {
    Seed4JModuleResource visibleModule = module(
      TestModuleSlug.VISIBLE_MODULE,
      "Visible module",
      Seed4JModuleOrganization.builder().addDependency(TestModuleSlug.MISSING_MODULE).build()
    );

    return resources(visibleModule);
  }

  private static Seed4JModulesResources resourcesWithVisibleModuleDependency() {
    Seed4JModuleResource consumer = module(
      TestModuleSlug.CONSUMER,
      "Consumer description",
      Seed4JModuleOrganization.builder().addDependency(TestModuleSlug.PROVIDER).build()
    );
    Seed4JModuleResource provider = module(TestModuleSlug.PROVIDER, "Provider description", Seed4JModuleOrganization.builder().build());

    return resources(consumer, provider);
  }

  private static Seed4JModulesResources resources(Seed4JModuleResource... modules) {
    Seed4JModulesResources resources = mock(Seed4JModulesResources.class);
    when(resources.stream()).thenAnswer(_ -> Stream.of(modules));
    when(resources.source(any())).thenReturn(new Seed4JModuleSourceId("test-source"));

    return resources;
  }

  private static Seed4JModuleResource module(Seed4JModuleSlugFactory slug, String operation, Seed4JModuleOrganization organization) {
    Seed4JModuleFactory noOpFactory = properties -> null;
    return Seed4JModuleResource.builder()
      .slug(slug)
      .withoutProperties()
      .apiDoc("Test", operation)
      .organization(organization)
      .tags("custom")
      .factory(noOpFactory);
  }

  private enum TestModuleSlug implements Seed4JModuleSlugFactory {
    VISIBLE_MODULE("visible-module"),
    MISSING_MODULE("missing-module"),
    CONSUMER("consumer"),
    PROVIDER("provider"),
    SEED4J_EXTENSION("seed4j-extension");

    private final String slug;

    TestModuleSlug(String slug) {
      this.slug = slug;
    }

    @Override
    public String get() {
      return slug;
    }

    @Override
    public Seed4JModuleRank rank() {
      return Seed4JModuleRank.RANK_D;
    }
  }

  private enum WrapModuleSlug implements Seed4JModuleSlugFactory {
    ALPHA("alpha"),
    BRAVO("bravo"),
    CHARLIE("charlie"),
    ALPHA_FIRST_LONG_DEPENDENCY("a".repeat(104)),
    ALPHA_SECOND_LONG_DEPENDENCY("b".repeat(104)),
    BRAVO_MULTICHUNK_DEPENDENCY("c".repeat(164)),
    CHARLIE_FIRST_EXACT_WIDTH_DEPENDENCY("d".repeat(13)),
    CHARLIE_SECOND_EXACT_WIDTH_DEPENDENCY("e".repeat(13));

    private final String slug;

    WrapModuleSlug(String slug) {
      this.slug = slug;
    }

    @Override
    public String get() {
      return slug;
    }

    @Override
    public Seed4JModuleRank rank() {
      return Seed4JModuleRank.RANK_D;
    }
  }
}
