package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.command.domain.distribution.DistributionMetadata;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import picocli.CommandLine.Model.CommandSpec;

@UnitTest
class Seed4JCommandsFactoryEngineTest {

  @ParameterizedTest
  @ValueSource(strings = { "--version", "-V", "--debug sources", "sources --help", "extension --help" })
  void shouldNotLoadTheModulesForACatalogFreeInvocation(String arguments) {
    LazySeed4JEngine engine = mock(LazySeed4JEngine.class);

    CommandSpec spec = factory(engine).buildCommandSpec(arguments.split(" "));

    verify(engine, never()).unavailability();
    assertThat(spec.subcommands()).containsKeys("sources", "extension").doesNotContainKey("list");
  }

  @ParameterizedTest
  @ValueSource(strings = { "", "--help", "list", "--debug apply init", "history", "completion bash" })
  void shouldLoadTheModulesWhenTheInvocationNeedsThem(String arguments) {
    LazySeed4JEngine engine = mock(LazySeed4JEngine.class);

    CommandSpec spec = factory(engine).buildCommandSpec(arguments.isEmpty() ? new String[0] : arguments.split(" "));

    verify(engine, times(1)).unavailability();
    assertThat(spec.subcommands()).containsKeys("sources", "list");
  }

  private static Seed4JCommandsFactory factory(LazySeed4JEngine engine) {
    DistributionMetadataApplicationService distribution = new DistributionMetadataApplicationService(DistributionMetadata::stable);
    ListModulesCommand list = new ListModulesCommand(engine, distribution);
    SourcesCommand sources = new SourcesCommand(engine, (declared, resolution) -> List.of());

    return new Seed4JCommandsFactory(
      List.of(list, sources, new ExtensionCommand()),
      new Seed4JVersionProvider("1", "2", "3", distribution),
      distribution,
      engine
    );
  }
}
