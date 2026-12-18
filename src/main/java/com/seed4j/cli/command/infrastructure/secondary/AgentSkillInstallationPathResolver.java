package com.seed4j.cli.command.infrastructure.secondary;

import com.seed4j.cli.command.domain.AgentSkillInstallationRequest;
import java.nio.file.Path;

@FunctionalInterface
interface AgentSkillInstallationPathResolver {
  Path resolve(AgentSkillInstallationRequest request);
}
