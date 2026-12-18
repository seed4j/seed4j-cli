package com.seed4j.cli.command.domain;

import com.seed4j.cli.shared.error.domain.Assert;

public record AgentSkillInstallationRequest(AgentSkillInstallationScope scope, AgentSkillDiscoveryConvention convention) {
  public AgentSkillInstallationRequest {
    Assert.notNull("scope", scope);
    Assert.notNull("convention", convention);
  }
}
