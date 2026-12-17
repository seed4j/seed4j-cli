package com.seed4j.cli.command.infrastructure.secondary;

import com.seed4j.cli.bootstrap.infrastructure.primary.JavaSeed4JCliHomeReader;
import com.seed4j.cli.command.domain.AgentSkillInstallationException;
import com.seed4j.cli.command.domain.AgentSkillInstallationRequest;
import com.seed4j.cli.shared.error.domain.Assert;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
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
    Path standardSkills = base.resolve(".agents/skills").toAbsolutePath().normalize();
    Path claudeSkills = base.resolve(".claude/skills").toAbsolutePath().normalize();
    Path destination = switch (request.convention()) {
      case STANDARD -> standardSkills.resolve("seed4j-cli");
      case CLAUDE_CODE -> claudeSkills.resolve("seed4j-cli");
    };
    validateDistinctDirectories(destination, standardSkills, claudeSkills);
    return destination;
  }

  private static void validateDistinctDirectories(Path destination, Path standardSkills, Path claudeSkills) {
    try {
      if (shareDirectory(standardSkills, claudeSkills)) {
        throw new AgentSkillInstallationException(
          "Could not install Seed4J CLI skill at %s. %s and %s resolve to the same directory. Configure distinct skill directories before retrying.".formatted(
            destination,
            standardSkills,
            claudeSkills
          ),
          null
        );
      }
    } catch (IOException exception) {
      throw new AgentSkillInstallationException(
        "Could not install Seed4J CLI skill at %s. Could not inspect skill directories %s and %s.".formatted(
          destination,
          standardSkills,
          claudeSkills
        ),
        exception
      );
    }
  }

  private static boolean shareDirectory(Path standardSkills, Path claudeSkills) throws IOException {
    DirectoryLocation standard = directoryLocation(standardSkills);
    DirectoryLocation claude = directoryLocation(claudeSkills);
    return standard.missingSuffix().equals(claude.missingSuffix()) && Files.isSameFile(standard.ancestor(), claude.ancestor());
  }

  private static DirectoryLocation directoryLocation(Path directory) throws IOException {
    Path ancestor = directory.getRoot().toRealPath();
    for (int index = 0; index < directory.getNameCount(); index++) {
      Path candidate = ancestor.resolve(directory.getName(index));
      try {
        ancestor = candidate.toRealPath();
        if (!Files.isDirectory(ancestor)) {
          throw new NotDirectoryException(candidate.toString());
        }
      } catch (NoSuchFileException exception) {
        if (Files.notExists(candidate, LinkOption.NOFOLLOW_LINKS)) {
          return new DirectoryLocation(ancestor, directory.subpath(index, directory.getNameCount()));
        }
        throw exception;
      }
    }
    return new DirectoryLocation(ancestor, Path.of(""));
  }

  private record DirectoryLocation(Path ancestor, Path missingSuffix) {}
}
