package com.seed4j.cli.command.infrastructure.primary;

import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.Seed4JCliApp;
import com.seed4j.cli.UnitTest;
import com.seed4j.cli.bootstrap.domain.Seed4JCliArguments;
import com.seed4j.cli.bootstrap.domain.Seed4JCliHome;
import com.seed4j.cli.bootstrap.infrastructure.secondary.SpringBootLocalCliRunner;
import com.seed4j.cli.command.infrastructure.secondary.AgentSkillInstallationFailures.FailPublication;
import com.seed4j.test.GitTestUtil;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Constants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@UnitTest
class AgentSkillInstallationCliIT {

  private static final List<Path> BUNDLED_FILES = List.of(
    Path.of("SKILL.md"),
    Path.of("references/applying-modules.md"),
    Path.of("references/module-set-planning.md")
  );

  @ParameterizedTest
  @MethodSource("installationDestinations")
  void shouldInstallOnlyAtTheSelectedDestination(
    String relativeDestination,
    List<String> options,
    @TempDir Path temporaryDirectory
  ) throws Exception {
    Files.createDirectory(temporaryDirectory.resolve("project"));
    Files.createDirectory(temporaryDirectory.resolve("home"));
    Path destination = temporaryDirectory.resolve(relativeDestination).toAbsolutePath().normalize();

    CliRunResult result = runSkillInstall(temporaryDirectory, TestCliLauncher.class, options);

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isZero();
    assertThat(result.stdout()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(destination));
    assertThat(result.stderr()).isEmpty();
    assertBundledTree(destination);
    installationDestinations()
      .map(arguments -> temporaryDirectory.resolve((String) arguments.get()[0]))
      .filter(path -> !path.equals(destination))
      .forEach(path -> assertThat(path).doesNotExist());
  }

  private static Stream<Arguments> installationDestinations() {
    return Stream.of(
      Arguments.of("project/.agents/skills/seed4j-cli", List.of()),
      Arguments.of("home/.agents/skills/seed4j-cli", List.of("--global")),
      Arguments.of("project/.claude/skills/seed4j-cli", List.of("--claude")),
      Arguments.of("home/.claude/skills/seed4j-cli", List.of("--claude", "--global"))
    );
  }

  private static void assertBundledTree(Path destination) throws IOException {
    try (Stream<Path> entries = Files.walk(destination)) {
      assertThat(entries.skip(1).map(destination::relativize)).containsExactlyInAnyOrder(
        Path.of("references"),
        Path.of("SKILL.md"),
        Path.of("references/applying-modules.md"),
        Path.of("references/module-set-planning.md")
      );
    }
    assertThat(Files.isDirectory(destination.resolve("references"), LinkOption.NOFOLLOW_LINKS)).isTrue();
    for (Path relativePath : BUNDLED_FILES) {
      Path installed = destination.resolve(relativePath);
      assertThat(Files.isRegularFile(installed, LinkOption.NOFOLLOW_LINKS)).isTrue();
      String resource = "/skills/seed4j-cli/" + relativePath.toString().replace(File.separatorChar, '/');
      try (InputStream bundled = Seed4JCliApp.class.getResourceAsStream(resource)) {
        assertThat(Files.readAllBytes(installed)).isEqualTo(bundled.readAllBytes());
      }
    }
  }

  @ParameterizedTest
  @MethodSource("installationDestinations")
  @EnabledOnOs({ OS.LINUX, OS.MAC })
  void shouldRefreshTheExistingSkillWhenBothConventionsShareADirectory(
    String relativeDestination,
    List<String> options,
    @TempDir Path temporaryDirectory
  ) throws Exception {
    Files.createDirectory(temporaryDirectory.resolve("project"));
    Files.createDirectory(temporaryDirectory.resolve("home"));
    Path base = temporaryDirectory.resolve(Path.of(relativeDestination).getName(0));
    Path standardSkills = base.resolve(".agents/skills");
    Path claudeSkills = base.resolve(".claude/skills");
    writeProjectFile(base, ".agents/skills/seed4j-cli/SKILL.md", "Existing skill\n");
    writeProjectFile(base, ".agents/skills/seed4j-cli/stale.md", "Stale\n");
    writeProjectFile(base, ".agents/skills/sibling/SKILL.md", "Sibling skill\n");
    Files.createDirectory(claudeSkills.getParent());
    Files.createSymbolicLink(claudeSkills, standardSkills);
    Path destination = temporaryDirectory.resolve(relativeDestination).toAbsolutePath().normalize();

    CliRunResult result = runSkillInstall(temporaryDirectory, TestCliLauncher.class, options);

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isZero();
    assertThat(result.stdout()).isEqualTo("Updated Seed4J CLI skill at %s.%n".formatted(destination));
    assertThat(result.stderr()).isEmpty();
    assertBundledTree(standardSkills.resolve("seed4j-cli"));
    assertBundledTree(claudeSkills.resolve("seed4j-cli"));
    assertThat(Files.readSymbolicLink(claudeSkills)).isEqualTo(standardSkills);
    assertThat(standardSkills.resolve("seed4j-cli/stale.md")).doesNotExist();
    assertThat(Files.readString(standardSkills.resolve("sibling/SKILL.md"))).isEqualTo("Sibling skill\n");
  }

  @Test
  @EnabledOnOs({ OS.LINUX, OS.MAC })
  void shouldInstallIntoASharedSkillsDirectoryBeforeItExists(@TempDir Path temporaryDirectory) throws Exception {
    Path project = Files.createDirectory(temporaryDirectory.resolve("project"));
    Files.createDirectory(temporaryDirectory.resolve("home"));
    Path standard = Files.createDirectory(project.resolve(".agents"));
    Path claude = Files.createSymbolicLink(project.resolve(".claude"), Path.of(".agents"));

    CliRunResult result = runSkillInstall(temporaryDirectory, TestCliLauncher.class, List.of("--claude"));

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isZero();
    assertThat(result.stdout()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(claude.resolve("skills/seed4j-cli")));
    assertThat(result.stderr()).isEmpty();
    assertBundledTree(standard.resolve("skills/seed4j-cli"));
    assertBundledTree(claude.resolve("skills/seed4j-cli"));
    assertThat(Files.readSymbolicLink(claude)).isEqualTo(Path.of(".agents"));
  }

  @Test
  @EnabledOnOs({ OS.LINUX, OS.MAC })
  void shouldInstallClaudeCodeSkillThroughALinkToASeparateDirectory(@TempDir Path temporaryDirectory) throws Exception {
    Path project = Files.createDirectory(temporaryDirectory.resolve("project"));
    Files.createDirectory(temporaryDirectory.resolve("home"));
    Path sharedSkills = Files.createDirectory(temporaryDirectory.resolve("shared-skills"));
    Files.createDirectory(project.resolve(".claude"));
    Path claudeSkills = Files.createSymbolicLink(project.resolve(".claude/skills"), sharedSkills);
    writeProjectFile(project, ".agents/skills/seed4j-cli/SKILL.md", "Separate standard skill\n");
    Map<Path, String> projectBefore = CliFixture.projectFiles(project);
    Path destination = claudeSkills.resolve("seed4j-cli");

    CliRunResult result = runSkillInstall(temporaryDirectory, TestCliLauncher.class, List.of("--claude"));

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isZero();
    assertThat(result.stdout()).isEqualTo("Installed Seed4J CLI skill at %s.%n".formatted(destination));
    assertThat(result.stderr()).isEmpty();
    assertBundledTree(sharedSkills.resolve("seed4j-cli"));
    assertThat(Files.readSymbolicLink(claudeSkills)).isEqualTo(sharedSkills);
    assertThat(CliFixture.projectFiles(project)).isEqualTo(projectBefore);
  }

  @Test
  void shouldRefreshOnlyTheSelectedClaudeCodeSkillAndPreserveTheProject(@TempDir Path temporaryDirectory) throws Exception {
    Path project = Files.createDirectory(temporaryDirectory.resolve("project"));
    Path userHome = Files.createDirectory(temporaryDirectory.resolve("home"));
    Path destination = project.resolve(".claude/skills/seed4j-cli");
    writeProjectFile(project, ".claude/skills/seed4j-cli/SKILL.md", "Manually modified\n");
    writeProjectFile(project, ".claude/skills/seed4j-cli/stale.md", "Stale\n");
    writeProjectFile(project, ".claude/skills/sibling/SKILL.md", "Sibling skill\n");
    writeProjectFile(project, ".claude/settings.json", "{}\n");
    writeProjectFile(project, ".agents/skills/seed4j-cli/SKILL.md", "Project standard skill\n");
    writeProjectFile(project, ".seed4j/modules/history.json", "{\"actions\":[]}\n");
    writeProjectFile(project, "generated.txt", "Generated project file\n");
    writeProjectFile(userHome, ".agents/skills/seed4j-cli/SKILL.md", "User standard skill\n");
    writeProjectFile(userHome, ".claude/skills/seed4j-cli/SKILL.md", "User Claude Code skill\n");
    CliFixture.loadGitConfig(project);
    GitTestUtil.execute(project, "add", "generated.txt", ".seed4j");
    GitTestUtil.execute(project, "commit", "-m", "Initialize project");
    Map<Path, String> projectBefore = CliFixture.projectFiles(project);
    projectBefore.keySet().removeIf(path -> path.startsWith(project.relativize(destination)));
    Map<Path, String> homeBefore = CliFixture.projectFiles(userHome);
    String headBefore = gitHead(project);
    byte[] indexBefore = Files.readAllBytes(project.resolve(".git/index"));

    CliRunResult result = runSkillInstall(temporaryDirectory, TestCliLauncher.class, List.of("--claude"));

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isZero();
    assertThat(result.stdout()).isEqualTo("Updated Seed4J CLI skill at %s.%n".formatted(destination));
    assertThat(result.stderr()).isEmpty();
    assertBundledTree(destination);
    Map<Path, String> projectAfter = CliFixture.projectFiles(project);
    projectAfter.keySet().removeIf(path -> path.startsWith(project.relativize(destination)));
    assertThat(projectAfter).isEqualTo(projectBefore);
    assertThat(CliFixture.projectFiles(userHome)).isEqualTo(homeBefore);
    assertThat(gitHead(project)).isEqualTo(headBefore);
    assertThat(Files.readAllBytes(project.resolve(".git/index"))).isEqualTo(indexBefore);
  }

  private static String gitHead(Path project) throws IOException {
    try (Git git = Git.open(project.toFile())) {
      return git.getRepository().resolve(Constants.HEAD).name();
    }
  }

  @Test
  void shouldRestoreTheSelectedClaudeCodeSkillAfterPublicationFails(@TempDir Path temporaryDirectory) throws Exception {
    Path project = Files.createDirectory(temporaryDirectory.resolve("project"));
    Files.createDirectory(temporaryDirectory.resolve("home"));
    Path destination = project.resolve(".claude/skills/seed4j-cli");
    writeProjectFile(project, ".claude/skills/seed4j-cli/SKILL.md", "Previous Claude Code skill\n");
    writeProjectFile(project, ".claude/skills/seed4j-cli/references/legacy.md", "Previous reference\n");
    writeProjectFile(project, ".agents/skills/seed4j-cli/SKILL.md", "Project standard skill\n");
    Map<Path, String> projectBefore = CliFixture.projectFiles(project);

    CliRunResult result = runSkillInstall(temporaryDirectory, FailPublication.class, List.of("--claude"));

    assertThat(result.exitCode()).withFailMessage(result.stderr()).isEqualTo(1);
    assertThat(result.stdout()).isEmpty();
    assertThat(result.stderr()).isEqualTo("Could not install Seed4J CLI skill at %s.%n".formatted(destination));
    assertThat(CliFixture.projectFiles(project)).isEqualTo(projectBefore);
    try (Stream<Path> entries = Files.list(destination.getParent())) {
      assertThat(entries).containsExactly(destination);
    }
  }

  private static void writeProjectFile(Path base, String relativePath, String content) throws IOException {
    Path file = base.resolve(relativePath);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private static CliRunResult runSkillInstall(Path temporaryDirectory, Class<?> launcher, List<String> options)
    throws IOException, InterruptedException
  {
    Path stdout = temporaryDirectory.resolve("stdout");
    Path stderr = temporaryDirectory.resolve("stderr");
    List<String> command = new ArrayList<>(List.of(javaExecutable().toString(), "-Duser.home=" + temporaryDirectory.resolve("home")));
    command.addAll(List.of("-cp", System.getProperty("java.class.path"), launcher.getName(), "skill", "install"));
    command.addAll(options);
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.environment().putAll(localSourcesResolution(temporaryDirectory));
    builder.environment().put("LOGGING_LEVEL_ROOT", "ERROR");
    Process process = builder
      .directory(temporaryDirectory.resolve("project").toFile())
      .redirectOutput(stdout.toFile())
      .redirectError(stderr.toFile())
      .start();
    if (!process.waitFor(60, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      throw new AssertionError("Skill installation did not finish");
    }
    return new CliRunResult(process.exitValue(), Files.readString(stdout), Files.readString(stderr));
  }

  private static Path javaExecutable() {
    return Path.of(System.getProperty("java.home"), "bin", "java");
  }

  public static final class TestCliLauncher {

    public static void main(String[] arguments) {
      Seed4JCliHome cliHome = new Seed4JCliHome(Path.of(System.getProperty("user.home")));
      int exitCode = new SpringBootLocalCliRunner(Seed4JCliApp.class, cliHome).run(new Seed4JCliArguments(arguments));
      System.exit(exitCode);
    }
  }

  private record CliRunResult(int exitCode, String stdout, String stderr) {}

  private static Map<String, String> localSourcesResolution(Path cacheParent) {
    return Map.of(
      "SEED4J_SOURCESRESOLUTION_OFFLINE",
      "true",
      "SEED4J_SOURCESRESOLUTION_LOCALREPOSITORY",
      Path.of(System.getProperty("user.home"), ".m2", "repository").toString(),
      "SEED4J_SOURCESRESOLUTION_CACHEFOLDER",
      cacheParent.resolve("seed4j-cache").toString()
    );
  }
}
