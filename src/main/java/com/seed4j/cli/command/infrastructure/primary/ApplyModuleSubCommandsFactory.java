package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.api.resource.Seed4JModuleResource;
import com.seed4j.cli.command.domain.distribution.ReleaseChannel;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import org.springframework.stereotype.Component;

@Component
class ApplyModuleSubCommandsFactory {

  private final LazySeed4JEngine engine;

  public ApplyModuleSubCommandsFactory(LazySeed4JEngine engine) {
    this.engine = engine;
  }

  public ApplyModuleSubCommand create(Seed4JModuleResource module) {
    return new ApplyModuleSubCommand(engine, module);
  }

  public UnavailableApplyModuleSubCommand createUnavailable(Seed4JModuleResource module, ReleaseChannel channel) {
    return new UnavailableApplyModuleSubCommand(module, channel);
  }
}
