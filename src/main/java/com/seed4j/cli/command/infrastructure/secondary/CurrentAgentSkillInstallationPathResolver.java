package com.seed4j.cli.command.infrastructure.secondary;

import com.seed4j.cli.bootstrap.infrastructure.primary.JavaSeed4JCliHomeReader;
import com.seed4j.cli.command.domain.AgentSkillInstallationRequest;
import com.seed4j.cli.shared.error.domain.Assert;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class CurrentAgentSkillInstallationPathResolver implements AgentSkillInstallationPathResolver {

  private final JavaSeed4JCliHomeReader cliHomeReader;
  private final Path workingDirectory;

  CurrentAgentSkillInstallationPathResolver(JavaSeed4JCliHomeReader cliHomeReader, @Value("${user.dir}") String workingDirectory) {
    Assert.notNull("cliHomeReader", cliHomeReader);
    Assert.notNull("workingDirectory", workingDirectory);
    this.cliHomeReader = cliHomeReader;
    this.workingDirectory = Path.of(workingDirectory);
  }

  @Override
  public Path resolve(AgentSkillInstallationRequest request) {
    Assert.notNull("request", request);
    Path base = switch (request.scope()) {
      case LOCAL -> workingDirectory;
      case GLOBAL -> cliHomeReader.path();
    };
    String discoveryDirectory = switch (request.convention()) {
      case STANDARD -> ".agents";
      case CLAUDE_CODE -> ".claude";
    };
    return base.resolve(discoveryDirectory).resolve("skills/seed4j-cli").toAbsolutePath().normalize();
  }
}
