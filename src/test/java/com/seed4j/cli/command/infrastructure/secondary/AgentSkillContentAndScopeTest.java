package com.seed4j.cli.command.infrastructure.secondary;

import static com.seed4j.cli.command.domain.AgentSkillDiscoveryConvention.STANDARD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.seed4j.cli.UnitTest;
import com.seed4j.cli.bootstrap.domain.Seed4JCliHome;
import com.seed4j.cli.bootstrap.infrastructure.primary.JavaSeed4JCliHomeReader;
import com.seed4j.cli.command.domain.AgentSkillDiscoveryConvention;
import com.seed4j.cli.command.domain.AgentSkillInstallationException;
import com.seed4j.cli.command.domain.AgentSkillInstallationRequest;
import com.seed4j.cli.command.domain.AgentSkillInstallationResult;
import com.seed4j.cli.command.domain.AgentSkillInstallationScope;
import com.seed4j.cli.command.domain.AgentSkillInstallationStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@UnitTest
class AgentSkillContentAndScopeTest {

  private static final String SKILL_FRONTMATTER = """
  ---
  name: seed4j-cli
  description: Use Seed4J CLI to initialize or modify projects by discovering the active runtime and safely planning and applying modules. Use when Seed4J is the chosen project generator, including implementing a new-project specification, adding Seed4J capabilities, or working with the seed4j command.
  ---
  """;

  @Test
  void shouldPublishTheCompleteBundledSkillForALocalFirstInstallation(@TempDir Path workingDirectory) throws Exception {
    ScopedInstallation installation = scopedInstallation(
      workingDirectory,
      workingDirectory.resolve("home"),
      workingDirectory.resolve(".agents/skills")
    );

    AgentSkillInstallationResult result = installation
      .installer()
      .install(new AgentSkillInstallationRequest(AgentSkillInstallationScope.LOCAL, STANDARD));

    assertThat(result.status()).isEqualTo(AgentSkillInstallationStatus.INSTALLED);
    assertThat(result.path().path()).isEqualTo(installation.fixture().destination().toAbsolutePath().normalize());
    assertThat(installation.fixture().destinationFileSnapshot()).isEqualTo(installation.fixture().bundledFileSnapshot());
  }

  @Test
  void shouldReadOnlyTheThreeCanonicalSkillResourcesFromTheCliCodeSource() throws Exception {
    BaseJarAgentSkillResources resources = new BaseJarAgentSkillResources();

    Map<Path, byte[]> bundledFiles = resources.read();

    assertThat(bundledFiles.keySet()).containsExactlyInAnyOrder(
      Path.of("SKILL.md"),
      Path.of("references/applying-modules.md"),
      Path.of("references/module-set-planning.md")
    );
    assertThat(new String(bundledFiles.get(Path.of("SKILL.md")), StandardCharsets.UTF_8)).startsWith(SKILL_FRONTMATTER);
    assertThat(new String(bundledFiles.get(Path.of("references/applying-modules.md")), StandardCharsets.UTF_8))
      .contains("seed4j apply <module> --plan")
      .contains("approval_policy = \"never\"")
      .contains("default_permissions = \":danger-full-access\"");
    assertThat(new String(bundledFiles.get(Path.of("references/module-set-planning.md")), StandardCharsets.UTF_8))
      .contains("seed4j apply-set <modules...> --plan")
      .contains("partial failure");
  }

  @Test
  void shouldKeepSemanticDiscoveryWithinTheSeed4JProjectGenerationBoundary() throws Exception {
    String skill = new String(new BaseJarAgentSkillResources().read().get(Path.of("SKILL.md")), StandardCharsets.UTF_8);
    String normalizedSkill = skill.replaceAll("\\s+", " ");

    assertThat(normalizedSkill)
      .contains("Use this skill when Seed4J is the chosen project generator")
      .contains("Do not use it for ordinary application bugs that do not involve Seed4J modules")
      .contains("authoring a new Seed4J module or runtime extension")
      .contains("another project generator");
  }

  @ParameterizedTest
  @CsvSource({ ".agents/skills, STANDARD", ".claude/skills, CLAUDE_CODE" })
  void shouldInstallGloballyUnderTheConfiguredCliHomeWithoutTouchingTheWorkingDirectory(
    String skillsDirectory,
    AgentSkillDiscoveryConvention convention,
    @TempDir Path temporaryDirectory
  ) throws Exception {
    Path userHome = temporaryDirectory.resolve("home");
    ScopedInstallation installation = scopedInstallation(temporaryDirectory.resolve("work"), userHome, userHome.resolve(skillsDirectory));

    AgentSkillInstallationResult result = installation
      .installer()
      .install(new AgentSkillInstallationRequest(AgentSkillInstallationScope.GLOBAL, convention));

    assertThat(result.status()).isEqualTo(AgentSkillInstallationStatus.INSTALLED);
    assertThat(result.path().path()).isEqualTo(installation.fixture().destination().toAbsolutePath().normalize());
    assertThat(installation.fixture().destinationFileSnapshot()).isEqualTo(installation.fixture().bundledFileSnapshot());
    try (Stream<Path> workingDirectoryEntries = Files.list(installation.workingDirectory())) {
      assertThat(workingDirectoryEntries).isEmpty();
    }
  }

  @Test
  void shouldLeaveTheSelectedDestinationUntouchedWhenTheOtherSkillsPathIsAFile(@TempDir Path temporaryDirectory) throws IOException {
    Path project = temporaryDirectory.resolve("project");
    Path standardSkills = project.resolve(".agents/skills");
    ScopedInstallation installation = scopedInstallation(project, temporaryDirectory.resolve("home"), standardSkills);
    Path claude = Files.createDirectory(project.resolve(".claude"));
    Path claudeSkills = Files.writeString(claude.resolve("skills"), "Existing file\n");
    AgentSkillInstallationRequest request = new AgentSkillInstallationRequest(AgentSkillInstallationScope.LOCAL, STANDARD);

    Throwable failure = catchThrowable(() -> installation.installer().install(request));

    assertThat(failure)
      .isInstanceOf(AgentSkillInstallationException.class)
      .hasMessageContainingAll("Could not inspect skill directories", standardSkills.toString(), claudeSkills.toString());
    assertThat(project.resolve(".agents")).doesNotExist();
    assertThat(Files.readString(claudeSkills)).isEqualTo("Existing file\n");
  }

  @Test
  @EnabledOnOs({ OS.LINUX, OS.MAC })
  void shouldLeaveTheSelectedDestinationUntouchedWhenTheOtherSkillsLinkIsDangling(@TempDir Path temporaryDirectory) throws IOException {
    Path project = temporaryDirectory.resolve("project");
    Path standardSkills = project.resolve(".agents/skills");
    ScopedInstallation installation = scopedInstallation(project, temporaryDirectory.resolve("home"), standardSkills);
    Path claude = Files.createDirectory(project.resolve(".claude"));
    Path claudeSkills = Files.createSymbolicLink(claude.resolve("skills"), Path.of("missing"));
    AgentSkillInstallationRequest request = new AgentSkillInstallationRequest(AgentSkillInstallationScope.LOCAL, STANDARD);

    Throwable failure = catchThrowable(() -> installation.installer().install(request));

    assertThat(failure)
      .isInstanceOf(AgentSkillInstallationException.class)
      .hasMessageContainingAll("Could not inspect skill directories", standardSkills.toString(), claudeSkills.toString());
    assertThat(project.resolve(".agents")).doesNotExist();
    assertThat(claude.resolve("missing")).doesNotExist();
    assertThat(Files.readSymbolicLink(claudeSkills)).isEqualTo(Path.of("missing"));
  }

  private static ScopedInstallation scopedInstallation(Path workingDirectory, Path userHome, Path skillsDirectory) throws IOException {
    Files.createDirectories(workingDirectory);
    AgentSkillInstallationFixture fixture = new AgentSkillInstallationFixture(skillsDirectory);
    CurrentAgentSkillInstallationPathResolver pathResolver = new CurrentAgentSkillInstallationPathResolver(
      new JavaSeed4JCliHomeReader(new Seed4JCliHome(userHome)),
      workingDirectory.toString()
    );
    FileSystemAgentSkillInstaller installer = new FileSystemAgentSkillInstaller(
      pathResolver,
      fixture::bundledFiles,
      new NioAgentSkillFileOperations()
    );
    return new ScopedInstallation(workingDirectory, fixture, installer);
  }

  private record ScopedInstallation(
    Path workingDirectory,
    AgentSkillInstallationFixture fixture,
    FileSystemAgentSkillInstaller installer
  ) {}
}
