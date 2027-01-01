package com.seed4j.cli.command.infrastructure.secondary;

import static com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngineFixture.lazyEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.seed4j.api.Seed4JModuleFactory;
import com.seed4j.api.resource.Seed4JModulePropertiesDefinition;
import com.seed4j.api.resource.Seed4JModulePropertyDefinition;
import com.seed4j.api.resource.Seed4JModuleRank;
import com.seed4j.api.resource.Seed4JModuleResource;
import com.seed4j.api.resource.Seed4JModuleSlugFactory;
import com.seed4j.cli.UnitTest;
import com.seed4j.cli.command.domain.distribution.DistributionIdentity;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.command.domain.distribution.DistributionModuleSlug;
import com.seed4j.cli.command.domain.distribution.ReleaseChannel;
import com.seed4j.cli.command.domain.distribution.Seed4JDependencyCoordinate;
import com.seed4j.cli.command.domain.distribution.Seed4JModuleAvailability;
import com.seed4j.cli.command.domain.distribution.Seed4JUpstreamCommit;
import com.seed4j.cli.command.domain.moduleset.ModuleSetBooleanParameterValue;
import com.seed4j.cli.command.domain.moduleset.ModuleSetModule;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPropertyDefaultValue;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPropertyDescription;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPropertyType;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.engine.Seed4JEngine;
import com.seed4j.engine.catalog.Seed4JHiddenModules;
import com.seed4j.engine.catalog.Seed4JModulesResources;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@UnitTest
class Seed4JModuleSetCatalogTest {

  @Test
  void shouldPreservePropertyDescriptionAndDefaultCompletionCandidate() {
    Seed4JModulePropertyDefinition property = Seed4JModulePropertyDefinition.optionalStringProperty("runtimeMode")
      .description("Runtime execution mode")
      .defaultValue("standard")
      .build();
    LazySeed4JEngine modules = modulesWith(property);
    Seed4JModuleSetCatalog catalog = new Seed4JModuleSetCatalog(modules, DistributionMetadata::stable);

    List<ModuleSetModule> catalogModules = catalog.modules();

    assertThat(catalogModules)
      .singleElement()
      .satisfies(module ->
        assertThat(module.properties())
          .singleElement()
          .satisfies(definition -> {
            assertThat(definition.description()).contains(new ModuleSetPropertyDescription("Runtime execution mode"));
            assertThat(definition.completionCandidates()).containsExactly("standard");
          })
      );
  }

  @ParameterizedTest
  @CsvSource({ "true, true", "false, false" })
  void shouldConvertBooleanPropertyDefaults(String literal, boolean expectedValue) {
    Seed4JModulePropertyDefinition property = Seed4JModulePropertyDefinition.optionalBooleanProperty("featureEnabled")
      .defaultValue(literal)
      .build();
    LazySeed4JEngine modules = modulesWith(property);
    Seed4JModuleSetCatalog catalog = new Seed4JModuleSetCatalog(modules, DistributionMetadata::stable);

    List<ModuleSetModule> catalogModules = catalog.modules();

    assertThat(catalogModules)
      .singleElement()
      .satisfies(module ->
        assertThat(module.properties())
          .singleElement()
          .satisfies(definition -> {
            assertThat(definition.type()).isEqualTo(ModuleSetPropertyType.BOOLEAN);
            assertThat(definition.defaultValue()).contains(
              new ModuleSetPropertyDefaultValue(new ModuleSetBooleanParameterValue(expectedValue), literal)
            );
          })
      );
  }

  @Test
  void shouldRejectInvalidBooleanPropertyDefault() {
    Seed4JModulePropertyDefinition property = Seed4JModulePropertyDefinition.optionalBooleanProperty("featureEnabled")
      .defaultValue("yes")
      .build();
    LazySeed4JEngine modules = modulesWith(property);
    Seed4JModuleSetCatalog catalog = new Seed4JModuleSetCatalog(modules, DistributionMetadata::stable);

    assertThatThrownBy(catalog::modules)
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Invalid BOOLEAN module set property default: yes");
  }

  @Test
  void shouldRejectConflictingPropertyTypesAcrossExternalResources() {
    Seed4JModulePropertyDefinition stringProperty = Seed4JModulePropertyDefinition.optionalStringProperty("shared").build();
    Seed4JModulePropertyDefinition integerProperty = Seed4JModulePropertyDefinition.optionalIntegerProperty("shared").build();
    LazySeed4JEngine modules = modulesWith(
      module(TestModuleSlug.STRING_PROPERTY, stringProperty),
      module(TestModuleSlug.INTEGER_PROPERTY, integerProperty)
    );
    Seed4JModuleSetCatalog catalog = new Seed4JModuleSetCatalog(modules, DistributionMetadata::stable);

    assertThatThrownBy(catalog::modules)
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Conflicting module set property types for shared: INTEGER, STRING");
  }

  @Test
  void shouldOmitUnavailableModuleFromExperimentalCatalog() {
    Seed4JModulePropertyDefinition property = Seed4JModulePropertyDefinition.optionalStringProperty("shared").build();
    LazySeed4JEngine modules = modulesWith(
      module(TestModuleSlug.STRING_PROPERTY, property),
      module(TestModuleSlug.SEED4J_EXTENSION, property)
    );
    DistributionMetadata metadata = new DistributionMetadata(
      new DistributionIdentity(
        ReleaseChannel.EXPERIMENTAL,
        Seed4JDependencyCoordinate.versioned("io.github.renanfranca", "seed4j-engine", "snapshot-version"),
        Optional.of(new Seed4JUpstreamCommit("0123456789abcdef0123456789abcdef01234567"))
      ),
      new Seed4JModuleAvailability(Set.of(new DistributionModuleSlug("seed4j-extension")))
    );
    Seed4JModuleSetCatalog catalog = new Seed4JModuleSetCatalog(modules, () -> metadata);

    List<ModuleSetModule> catalogModules = catalog.modules();

    assertThat(catalogModules)
      .extracting(module -> module.slug().value())
      .containsExactly("string-property");
  }

  private static LazySeed4JEngine modulesWith(Seed4JModulePropertyDefinition property) {
    return modulesWith(module(TestModuleSlug.BOOLEAN_DEFAULT, property));
  }

  private static Seed4JModuleResource module(TestModuleSlug slug, Seed4JModulePropertyDefinition property) {
    Seed4JModuleFactory noOpFactory = properties -> null;
    return Seed4JModuleResource.builder()
      .slug(slug)
      .propertiesDefinition(Seed4JModulePropertiesDefinition.builder().add(property).build())
      .apiDoc("Test", "Property definition")
      .standalone()
      .tags("test")
      .factory(noOpFactory);
  }

  private static LazySeed4JEngine modulesWith(Seed4JModuleResource... resources) {
    Seed4JEngine seed4JEngine = mock(Seed4JEngine.class);
    LazySeed4JEngine modules = lazyEngine(seed4JEngine);
    Seed4JModulesResources modulesResources = new Seed4JModulesResources(List.of(resources), new Seed4JHiddenModules(List.of(), List.of()));
    when(seed4JEngine.modules()).thenReturn(modulesResources);
    return modules;
  }

  private enum TestModuleSlug implements Seed4JModuleSlugFactory {
    BOOLEAN_DEFAULT(Seed4JModuleRank.RANK_D, "boolean-default"),
    STRING_PROPERTY(Seed4JModuleRank.RANK_C, "string-property"),
    INTEGER_PROPERTY(Seed4JModuleRank.RANK_B, "integer-property"),
    SEED4J_EXTENSION(Seed4JModuleRank.RANK_A, "seed4j-extension");

    private final Seed4JModuleRank rank;
    private final String slug;

    TestModuleSlug(Seed4JModuleRank rank, String slug) {
      this.rank = rank;
      this.slug = slug;
    }

    @Override
    public String get() {
      return slug;
    }

    @Override
    public Seed4JModuleRank rank() {
      return rank;
    }
  }
}
