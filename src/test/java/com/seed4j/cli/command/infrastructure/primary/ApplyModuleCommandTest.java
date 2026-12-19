package com.seed4j.cli.command.infrastructure.primary;

import static com.seed4j.cli.command.infrastructure.primary.CliFixture.commandLine;
import static com.seed4j.cli.command.infrastructure.primary.CliFixture.experimentalCommandLine;
import static com.seed4j.cli.command.infrastructure.primary.CliFixture.projectFiles;
import static com.seed4j.cli.command.infrastructure.primary.CliFixture.setupProjectTestFolder;
import static org.assertj.core.api.Assertions.assertThat;

import com.seed4j.cli.IntegrationTest;
import com.seed4j.history.infrastructure.primary.JavaProjectHistories;
import com.seed4j.history.infrastructure.primary.ProjectHistorySummary;
import com.seed4j.module.application.Seed4JModulesApplicationService;
import com.seed4j.module.infrastructure.secondary.git.GitTestUtil;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
@IntegrationTest
class ApplyModuleCommandTest {

  private static final String PROJECT_NAME = "projectName";
  private static final String BASE_NAME = "baseName";
  private static final String END_OF_LINE = "endOfLine";
  private static final String INDENT_SIZE = "indentSize";
  private static final String PACKAGE_NAME = "packageName";

  @Autowired
  private JavaProjectHistories projects;

  @Autowired
  private Seed4JModulesApplicationService modules;

  @Nested
  class CommandContract {

    @Test
    void shouldNotApplyWithoutModuleSlugSubcommand(CapturedOutput output) {
      String[] args = { "apply" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(output).contains("Missing required subcommand").contains("init").contains("prettier");
    }

    @Test
    void shouldEscapeCommandDescriptionInHelpCommand(CapturedOutput output) {
      String[] args = { "apply", "--help" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output).doesNotContain(
        "[picocli WARN] Could not format 'Add JaCoCo for code coverage reporting and 100% coverage check' (Underlying error: Conversion = c, Flags =  ). Using raw String: '%n' format strings have not been replaced with newlines. Please ensure to escape '%' characters with another '%'."
      );
    }

    @Test
    void shouldDisplayModuleSlugsInHelpCommand(CapturedOutput output) {
      String[] args = { "apply", "--help" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output)
        .contains(
          """
          Apply seed4j specific module
            -h, --help      Show this help message and exit.
            -V, --version   Print version information and exit.
          Commands:
          """
        )
        .contains("init")
        .contains("Init project")
        .contains("prettier")
        .contains("Format project with prettier");
    }

    @Test
    void shouldDisplayModuleSlugsInAlphabeticalOrderInApplyHelpCommand(CapturedOutput output) {
      String[] args = { "apply", "--help" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output.toString().indexOf("angular-core"))
        .withFailMessage("Command 'angular-core' should appear before 'gradle-java' in alphabetical order")
        .isLessThan(output.toString().indexOf("gradle-java"));
    }

    @Test
    void shouldHideUnavailableModuleFromExperimentalApplyHelp(CapturedOutput output) {
      String[] args = { "apply", "--help" };

      int exitCode = experimentalCommandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output).contains("Commands:").contains("spring-boot").doesNotContain("seed4j-extension");
    }

    @Test
    void shouldRejectDirectUnavailableModuleBeforeCreatingOrInspectingProject(@TempDir Path temporaryDirectory) {
      Path projectPath = temporaryDirectory.resolve("project-that-must-not-be-created");
      StringWriter errorOutput = new StringWriter();
      picocli.CommandLine commandLine = experimentalCommandLine(modules, projects);
      commandLine.setErr(new PrintWriter(errorOutput, true));
      String[] args = { "apply", "seed4j-extension", "--project-path", projectPath.toString() };

      int exitCode = commandLine.execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(errorOutput).hasToString(
        "ERROR: Module 'seed4j-extension' is unavailable in the experimental channel because Central Portal snapshots expire and generated extensions would not remain rebuildable. Install seed4j-cli@latest to generate a stable Seed4J extension. No changes were applied.\n"
      );
      assertThat(projectPath).doesNotExist();
    }

    @Test
    void shouldExplainCommitOptionInitializesGitAndNoCommitSkipsGit(CapturedOutput output) {
      String[] args = { "apply", "init", "--help" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output)
        .contains("Initialize Git if needed and commit generated changes")
        .contains("--no-commit skips Git init and commit");
    }
  }

  @Nested
  class Planning {

    @Test
    void shouldPlanInitModuleWithExplicitAndDefaultParameterSources(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "pnpm",
        "--plan",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output)
        .contains(
          """
          Plan for module: init
          Project path: %s

          Dependency plan:

          ✓ No dependencies.

          Resolved parameters:

          ✓ projectName: Seed4J Sample Application
            Source: explicit CLI input
            CLI option: --project-name

          ✓ baseName: seed4jSampleApplication
            Source: explicit CLI input
            CLI option: --base-name

          ✓ nodePackageManager: pnpm
            Source: explicit CLI input
            CLI option: --node-package-manager
          """.formatted(projectPath)
        )
        .contains(
          """
          ✓ endOfLine: lf
            Source: default
            CLI option: --end-of-line
          """
        )
        .contains("No changes were applied.")
        .doesNotContain("Missing required parameters:");
    }

    @Test
    void shouldPlanInitWithoutCreatingNonexistentProject(@TempDir Path temporaryDirectory, CapturedOutput output) {
      Path projectPath = temporaryDirectory.resolve("nonexistent-project");

      int exitCode = commandLine(modules, projects).execute(
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "sampleApplication",
        "--project-name",
        "Sample application",
        "--node-package-manager",
        "npm",
        "--plan"
      );

      assertThat(exitCode).isZero();
      assertThat(projectPath).doesNotExist();
      assertThat(output).contains("No changes were applied.").doesNotContain("Missing required parameters:");
    }

    @ParameterizedTest
    @ValueSource(strings = { "apply", "apply-set" })
    void shouldPlanUsingSeed4J220HistoryWithoutMigration(String command, CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      Path history = projectPath.resolve(".seed4j/modules");
      Files.writeString(
        history.resolve("20260101120000-init.json"),
        """
        {
          "module": "init",
          "date": "2026-01-01T12:00:00Z",
          "properties": {
            "baseName": "legacyApplication",
            "projectName": "Legacy application",
            "nodePackageManager": "npm",
            "indentSize": 2
          }
        }
        """
      );
      Files.writeString(
        history.resolve("20260102120000000-init.json"),
        """
        {
          "module": "init",
          "date": "2026-01-02T12:00:00Z",
          "properties": { "indentSize": 4 }
        }
        """
      );
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBefore = GitTestUtil.getCommits(projectPath);

      int exitCode = commandLine(modules, projects).execute(command, "init", "--project-path", projectPath.toString(), "--plan");

      assertThat(exitCode).isZero();
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBefore);
      assertThat(projects.get(projectPath.toString()).modules()).containsExactly("init", "init");
      assertThat(output)
        .contains("✓ indentSize: 4\n" + (command.equals("apply") ? "  " : "    ") + "Source: project history")
        .contains("✓ baseName: legacyApplication", "✓ projectName: Legacy application", "✓ nodePackageManager: npm")
        .doesNotContain("Missing required parameters:");
      if (command.equals("apply-set")) {
        assertThat(output).contains("1. init (reapplied)", "Status: VALID");
      }
    }

    @Test
    void shouldPlanInitModuleWithHistorySourcesAndExplicitOverrides(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] applyArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int applyExitCode = commandLine(modules, projects).execute(applyArgs);
      assertThat(applyExitCode).isZero();
      ProjectHistorySummary historyBeforePlan = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforePlan = GitTestUtil.getCommits(projectPath);
      String[] planArgs = { "apply", "init", "--project-path", projectPath.toString(), "--base-name", "explicitOverride", "--plan" };

      int exitCode = commandLine(modules, projects).execute(planArgs);

      assertThat(exitCode).isZero();
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforePlan.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforePlan.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforePlan);
      assertThat(output)
        .contains(
          """
          ✓ projectName: Seed4J Sample Application
            Source: project history
            CLI option: --project-name
            Note: already selected by project history; omit this option to keep it.

          ✓ baseName: explicitOverride
            Source: explicit CLI input
            CLI option: --base-name
          """
        )
        .contains(
          """
          ✓ nodePackageManager: npm
            Source: project history
            CLI option: --node-package-manager
            Note: already selected by project history; omit this option to keep it.
          """
        )
        .contains("No changes were applied.")
        .doesNotContain("Missing required parameters:");
    }

    @Test
    void shouldPlanModuleDependencyStatuses(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] applyArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int applyExitCode = commandLine(modules, projects).execute(applyArgs);
      assertThat(applyExitCode).isZero();
      ProjectHistorySummary historyBeforePlan = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforePlan = GitTestUtil.getCommits(projectPath);
      String[] planArgs = { "apply", "angular-core", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(planArgs);

      assertThat(exitCode).isZero();
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforePlan.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforePlan.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforePlan);
      assertThat(output).contains(
        """
        Dependency plan:

        ✓ module:init - already applied
        ○ module:prettier - pending

        Resolved parameters:
        """
      );
    }

    @Test
    void shouldNotApplyModuleWhenDirectDependencyIsMissing(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      ProjectHistorySummary historyBeforeApply = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforeApply = GitTestUtil.getCommits(projectPath);
      String[] args = { "apply", "angular-core", "--project-path", projectPath.toString(), "--package-name", "com.mycompany.myapp" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforeApply.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforeApply.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforeApply);
      assertThat(output.getErr())
        .contains(
          """
          Cannot apply module: angular-core

          Missing required dependencies:

          ○ module:prettier - pending

          Next action: apply every pending module and one module from each pending choice, then retry this module.
          No changes were applied.
          """
        )
        .doesNotContain("module:init");
    }

    @Test
    void shouldPlanTransitiveModuleDependenciesInLandscapeOrder(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "optional-typescript", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output).contains(
        """
        Dependency plan:

        ○ module:init - pending
        ○ module:prettier - pending
        ○ module:typescript - pending

        Resolved parameters:
        """
      );
    }

    @Test
    void shouldNotApplyModuleWithTransitiveDependenciesMissing(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      ProjectHistorySummary historyBeforeApply = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforeApply = GitTestUtil.getCommits(projectPath);
      String[] args = { "apply", "optional-typescript", "--project-path", projectPath.toString() };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforeApply.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforeApply.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforeApply);
      assertThat(output.getErr())
        .contains(
          """
          Missing required dependencies:

          ○ module:prettier - pending
          ○ module:typescript - pending
          """
        )
        .doesNotContain("module:init");
    }

    @Test
    void shouldPlanTransitiveModuleAndFeatureDependenciesInLandscapeOrder(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "seed4j-extension", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output).contains(
        """
        Dependency plan:

        ○ feature:java-build-tool - pending choice: gradle-java, maven-java
        ○ module:java-base - pending
        ○ module:spring-boot - pending

        Resolved parameters:
        """
      );
    }

    @Test
    void shouldPlanFeatureDependencyStatuses(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      String[] mavenJavaArgs = { "apply", "maven-java", "--project-path", projectPath.toString(), "--package-name", "com.mycompany.myapp" };
      int mavenJavaExitCode = commandLine(modules, projects).execute(mavenJavaArgs);
      assertThat(mavenJavaExitCode).isZero();
      ProjectHistorySummary historyBeforePlan = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforePlan = GitTestUtil.getCommits(projectPath);
      String[] planArgs = { "apply", "sonarqube-java-backend", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(planArgs);

      assertThat(exitCode).isZero();
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforePlan.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforePlan.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforePlan);
      assertThat(output).contains(
        """
        Dependency plan:

        ✓ feature:java-build-tool - satisfied by maven-java
        ○ feature:code-coverage-java - pending choice: jacoco, jacoco-with-min-coverage-check

        Resolved parameters:
        """
      );
    }

    @Test
    void shouldNotApplyModuleWhenFeatureDependencyIsMissing(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      String[] mavenJavaArgs = { "apply", "maven-java", "--project-path", projectPath.toString(), "--package-name", "com.mycompany.myapp" };
      int mavenJavaExitCode = commandLine(modules, projects).execute(mavenJavaArgs);
      assertThat(mavenJavaExitCode).isZero();
      ProjectHistorySummary historyBeforeApply = projects.get(projectPath.toString());
      Map<Path, String> filesBefore = projectFiles(projectPath);
      List<String> commitsBeforeApply = GitTestUtil.getCommits(projectPath);
      String[] args = { "apply", "sonarqube-java-backend", "--project-path", projectPath.toString() };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(projects.get(projectPath.toString()).modules()).containsExactlyElementsOf(historyBeforeApply.modules());
      assertThat(projects.get(projectPath.toString()).properties()).isEqualTo(historyBeforeApply.properties());
      assertThat(projectFiles(projectPath)).isEqualTo(filesBefore);
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforeApply);
      assertThat(output.getErr())
        .contains(
          """
          Missing required dependencies:

          ○ feature:code-coverage-java - pending choice: jacoco, jacoco-with-min-coverage-check
          """
        )
        .doesNotContain("feature:java-build-tool");
    }

    @Test
    void shouldNotApplyInitModuleMissingRequiredOptions(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "init", "--project-path", projectPath.toString() };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(output)
        .contains("Missing required")
        .contains("'--base-name=<basename*>'")
        .contains("'--project-name=<projectname*>'")
        .contains("Project short name (only letters and numbers) e.g.")
        .contains("seed4jSampleApplication (required)")
        .contains("Project full name e.g. Seed4J Sample Application")
        .contains("(required)");
    }

    @Test
    void shouldReportMissingDependenciesBeforeMissingRequiredOptions(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      String[] args = { "apply", "angular-core", "--project-path", projectPath.toString() };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(output.getErr())
        .contains("Cannot apply module: angular-core")
        .contains("○ module:prettier - pending")
        .doesNotContain("Missing required options")
        .doesNotContain("--package-name=<packagename*>");
    }

    @Test
    void shouldShowExampleValuesInHelpDescription(CapturedOutput output) {
      String[] args = { "apply", "init", "--help" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output)
        .contains("Project short name (only letters and numbers) e.g.")
        .contains("seed4jSampleApplication (required)")
        .contains("Node package manager e.g. npm, pnpm (required)")
        .contains("Project full name e.g. Seed4J Sample Application")
        .contains("(required)");
    }

    @Test
    void shouldPlanInitModuleMissingRequiredOptions(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "init", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output)
        .contains(
          """
          Plan for module: init
          Project path: %s

          Dependency plan:

          ✓ No dependencies.

          Resolved parameters:
          """.formatted(projectPath)
        )
        .contains(
          """
          Missing required parameters:

          ○ projectName:
            CLI option: --project-name
            Note: pass this option or apply a module that records it in project history.

          ○ baseName:
            CLI option: --base-name
            Note: pass this option or apply a module that records it in project history.
          """
        )
        .contains("No changes were applied.");
    }

    @Test
    void shouldPlanModuleWithoutResolvedParameters(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "front-hexagonal-architecture", "--project-path", projectPath.toString(), "--plan" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output)
        .contains(
          """
          Plan for module: front-hexagonal-architecture
          Project path: %s

          Dependency plan:

          ✓ No dependencies.

          Resolved parameters:

          No changes were applied.
          """.formatted(projectPath)
        )
        .doesNotContain("Missing required parameters:");
    }
  }

  @Nested
  class Execution {

    @Test
    void shouldApplyInitModuleWithRequiredOptions() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).contains("Apply module: init");
      assertThat(projectPropertyValue(projectPath, PROJECT_NAME)).isEqualTo("Seed4J Sample Application");
      assertThat(projectPropertyValue(projectPath, BASE_NAME)).isEqualTo("seed4jSampleApplication");
    }

    @Test
    void shouldApplyModuleWhenFeatureDependenciesAreSatisfiedByHistory(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initExitCode = commandLine(modules, projects).execute(initArgs);
      assertThat(initExitCode).isZero();
      String[] mavenJavaArgs = { "apply", "maven-java", "--project-path", projectPath.toString(), "--package-name", "com.mycompany.myapp" };
      int mavenJavaExitCode = commandLine(modules, projects).execute(mavenJavaArgs);
      assertThat(mavenJavaExitCode).isZero();
      String[] jacocoArgs = { "apply", "jacoco", "--project-path", projectPath.toString() };
      int jacocoExitCode = commandLine(modules, projects).execute(jacocoArgs);
      assertThat(jacocoExitCode).isZero();
      String[] args = { "apply", "sonarqube-java-backend", "--project-path", projectPath.toString() };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).contains("Apply module: sonarqube-java-backend");
      assertThat(output.getErr()).doesNotContain("Cannot apply module: sonarqube-java-backend");
    }

    @Test
    void shouldApplyInitModuleWithCommitDefaultValue() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).contains("Apply module: init");
    }

    private Object projectPropertyValue(Path projectPath, String propertyKey) {
      ProjectHistorySummary history = projects.get(projectPath.toString());
      return history.properties().getOrDefault(propertyKey, null);
    }

    @Test
    void shouldApplyInitModuleWithCommit() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
        "--commit",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).contains("Apply module: init");
    }

    @Test
    void shouldApplyInitModuleWithoutCommit() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
        "--no-commit",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
    }

    @Test
    void shouldNotApplyModuleWithInvalidBaseName() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "my.New@pp",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(1);
    }

    @Test
    void shouldApplyInitModuleWithIndentation() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4JSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
        "--indent-size",
        "4",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(projectPropertyValue(projectPath, INDENT_SIZE)).isEqualTo(4);
    }

    @Test
    void shouldApplyInitModuleWithEndOfLine() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
        "--end-of-line",
        "lf",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(projectPropertyValue(projectPath, END_OF_LINE)).isEqualTo("lf");
    }

    @Test
    void shouldPersistExplicitOverridesAndRetainEarlierParameters() throws IOException {
      Path projectPath = setupProjectTestFolder();
      int initExitCode = commandLine(modules, projects).execute(
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "sampleApplication",
        "--project-name",
        "Original",
        "--node-package-manager",
        "npm"
      );
      assertThat(initExitCode).isZero();

      int overrideExitCode = commandLine(modules, projects).execute(
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--project-name",
        "Atualizado"
      );
      int javaExitCode = commandLine(modules, projects).execute(
        "apply",
        "maven-java",
        "--project-path",
        projectPath.toString(),
        "--package-name",
        "com.example.app"
      );

      assertThat(overrideExitCode).isZero();
      assertThat(javaExitCode).isZero();
      assertThat(projects.get(projectPath.toString()).properties())
        .containsEntry("baseName", "sampleApplication")
        .containsEntry("projectName", "Atualizado")
        .containsEntry("nodePackageManager", "npm")
        .containsEntry("packageName", "com.example.app")
        .doesNotContainKey("endOfLine");
      assertThat(Files.readString(projectPath.resolve("README.md"))).contains("Atualizado");
      assertThat(Files.readString(projectPath.resolve("pom.xml"))).contains("com.example.app", "sampleApplication");
    }

    @Test
    void shouldReuseParametersFromPreviousModuleApplications() throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initModuleArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      int initModuleExitCode = commandLine(modules, projects).execute(initModuleArgs);
      assertThat(initModuleExitCode).isZero();
      String[] mavenJavaModuleArgs = {
        "apply",
        "maven-java",
        "--project-path",
        projectPath.toString(),
        "--package-name",
        "com.my.company",
      };

      int mavenJavaModuleExitCode = commandLine(modules, projects).execute(mavenJavaModuleArgs);

      assertThat(mavenJavaModuleExitCode).isZero();
      assertThat(projectPropertyValue(projectPath, PROJECT_NAME)).isEqualTo("Seed4J Sample Application");
      assertThat(projectPropertyValue(projectPath, BASE_NAME)).isEqualTo("seed4jSampleApplication");
      assertThat(projectPropertyValue(projectPath, PACKAGE_NAME)).isEqualTo("com.my.company");
    }
  }

  @Nested
  class JsonPlan {

    @Test
    void shouldPrintInitPlanAsJsonWithParameterSources(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "pnpm",
        "--plan",
        "--json",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output.getOut())
        .startsWith(
          """
          {
            "schemaVersion" : 1,
            "module" : "init",
            "projectPath" : "%s",
            "ready" : true,
            "dependencies" : [ ],
            "parameters" : [ {
              "key" : "projectName",
              "value" : "Seed4J Sample Application",
              "source" : "explicit",
              "cliOption" : "--project-name"
            }, {
          """.formatted(projectPath)
        )
        .contains(
          """
              "key" : "endOfLine",
              "value" : "lf",
              "source" : "default",
              "cliOption" : "--end-of-line"
          """
        )
        .endsWith(
          """
            } ],
            "missingRequiredParameters" : [ ]
          }
          """
        )
        .doesNotContain("No changes were applied.");
    }

    @Test
    void shouldPrintPendingModuleAndFeatureDependenciesAsJson(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] initArgs = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
      };
      assertThat(commandLine(modules, projects).execute(initArgs)).isZero();
      String[] mavenJavaArgs = { "apply", "maven-java", "--project-path", projectPath.toString(), "--package-name", "com.mycompany.myapp" };
      assertThat(commandLine(modules, projects).execute(mavenJavaArgs)).isZero();
      List<String> commitsBeforePlan = GitTestUtil.getCommits(projectPath);
      String[] planArgs = { "apply", "sonarqube-java-backend", "--project-path", projectPath.toString(), "--plan", "--json" };

      int exitCode = commandLine(modules, projects).execute(planArgs);

      assertThat(exitCode).isZero();
      assertThat(GitTestUtil.getCommits(projectPath)).isEqualTo(commitsBeforePlan);
      assertThat(output.getOut()).contains(
        """
          "ready" : false,
          "dependencies" : [ {
            "type" : "feature",
            "slug" : "java-build-tool",
            "status" : "satisfied_by",
            "provider" : "maven-java",
            "candidates" : [ ]
          }, {
            "type" : "feature",
            "slug" : "code-coverage-java",
            "status" : "pending_choice",
            "provider" : null,
            "candidates" : [ "jacoco", "jacoco-with-min-coverage-check" ]
          } ],
        """
      );
    }

    @Test
    void shouldPrintMissingRequiredParametersAsJson(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = { "apply", "init", "--project-path", projectPath.toString(), "--plan", "--json" };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isZero();
      assertThat(output.getOut())
        .contains("\"ready\" : false,")
        .contains(
          """
              "key" : "baseName",
              "cliOption" : "--base-name"
          """
        );
    }

    @Test
    void shouldRejectJsonWithoutPlanBeforeApplyingModule(CapturedOutput output) throws IOException {
      Path projectPath = setupProjectTestFolder();
      String[] args = {
        "apply",
        "init",
        "--project-path",
        projectPath.toString(),
        "--base-name",
        "seed4jSampleApplication",
        "--project-name",
        "Seed4J Sample Application",
        "--node-package-manager",
        "npm",
        "--json",
      };

      int exitCode = commandLine(modules, projects).execute(args);

      assertThat(exitCode).isEqualTo(2);
      assertThat(GitTestUtil.getCommits(projectPath)).isEmpty();
      assertThat(projects.get(projectPath.toString()).modules()).isEmpty();
      assertThat(output.getErr()).contains(
        """
        --json is only supported with --plan. Run `seed4j apply init --plan --json` to inspect the plan as JSON.
        No changes were applied.
        """
      );
    }
  }
}
