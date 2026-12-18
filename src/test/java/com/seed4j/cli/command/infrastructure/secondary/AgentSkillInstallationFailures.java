package com.seed4j.cli.command.infrastructure.secondary;

import com.seed4j.cli.Seed4JCliApp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import org.springframework.boot.Banner.Mode;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

public final class AgentSkillInstallationFailures {

  private AgentSkillInstallationFailures() {}

  static AgentSkillFileOperations stagingWrite() {
    return new WriteFailingFileOperations();
  }

  static AgentSkillFileOperations stagingPreparation() {
    return new TemporaryDirectoryFailingFileOperations();
  }

  static AgentSkillFileOperations firstInstallationPublication() {
    return new MoveFailingFileOperations(Set.of(1));
  }

  static AgentSkillFileOperations previousInstallationBackup() {
    return new MoveFailingFileOperations(Set.of(1));
  }

  static AgentSkillFileOperations stagingDisappearsDuringFirstInstallationPublication() {
    return new StagingDisappearingPublicationFileOperations();
  }

  static AgentSkillFileOperations backupDisappearsDuringUpdatePublication(Path destination) {
    return new BackupDisappearingUpdatePublicationFileOperations(destination);
  }

  static AgentSkillFileOperations publication() {
    return new MoveFailingFileOperations(Set.of(2));
  }

  static AgentSkillFileOperations publicationAndRestoration() {
    return new MoveFailingFileOperations(Set.of(2, 3));
  }

  static AgentSkillFileOperations publicationAndStagingCleanup() {
    return new PublicationAndStagingCleanupFailingFileOperations();
  }

  static AgentSkillFileOperations backupCleanup() {
    return new DeleteFailingFileOperations();
  }

  static AgentSkillFileOperations removedBackupCleanup() {
    return new DeleteThenFailingFileOperations();
  }

  public static final class FailPublication {

    public static void main(String[] arguments) {
      ConfigurableApplicationContext context = new SpringApplicationBuilder(Seed4JCliApp.class)
        .bannerMode(Mode.OFF)
        .web(WebApplicationType.NONE)
        .properties("spring.config.location=classpath:/config/")
        .lazyInitialization(true)
        .initializers(application -> {
          GenericApplicationContext beans = (GenericApplicationContext) application;
          beans.registerBean(
            "failingPublication",
            AgentSkillFileOperations.class,
            AgentSkillInstallationFailures::publication,
            definition -> definition.setPrimary(true)
          );
        })
        .run(arguments);
      System.exit(SpringApplication.exit(context));
    }
  }

  private static final class WriteFailingFileOperations extends NioAgentSkillFileOperations {

    @Override
    public void write(Path path, byte[] content) throws IOException {
      throw new IOException("staging denied");
    }
  }

  private static final class TemporaryDirectoryFailingFileOperations extends NioAgentSkillFileOperations {

    @Override
    public Path createTemporaryDirectory(Path directory, String prefix) throws IOException {
      throw new IOException("staging directory denied");
    }
  }

  private static final class MoveFailingFileOperations extends NioAgentSkillFileOperations {

    private final Set<Integer> failingMoves;
    private int moveCount;

    private MoveFailingFileOperations(Set<Integer> failingMoves) {
      this.failingMoves = failingMoves;
    }

    @Override
    public void move(Path source, Path destination) throws IOException {
      moveCount++;
      if (failingMoves.contains(moveCount)) {
        throw new IOException("move denied");
      }
      super.move(source, destination);
    }
  }

  private static final class StagingDisappearingPublicationFileOperations extends NioAgentSkillFileOperations {

    @Override
    public void move(Path source, Path destination) throws IOException {
      super.delete(source);
      throw new IOException("publication failed after staging disappeared");
    }
  }

  private static final class BackupDisappearingUpdatePublicationFileOperations extends NioAgentSkillFileOperations {

    private final Path installedSkill;
    private Path backup;

    private BackupDisappearingUpdatePublicationFileOperations(Path installedSkill) {
      this.installedSkill = installedSkill;
    }

    @Override
    public void move(Path source, Path destination) throws IOException {
      if (source.equals(installedSkill)) {
        super.move(source, destination);
        backup = destination;
        return;
      }
      if (source.equals(backup)) {
        super.move(source, destination);
        return;
      }
      super.delete(backup);
      throw new IOException("publication failed after backup disappeared");
    }
  }

  private static final class DeleteFailingFileOperations extends NioAgentSkillFileOperations {

    @Override
    public void delete(Path path) throws IOException {
      throw new IOException("cleanup denied");
    }
  }

  private static final class DeleteThenFailingFileOperations extends NioAgentSkillFileOperations {

    @Override
    public void delete(Path path) throws IOException {
      super.delete(path);
      throw new IOException("cleanup failed after deletion");
    }
  }

  private static final class PublicationAndStagingCleanupFailingFileOperations extends NioAgentSkillFileOperations {

    private int moveCount;

    @Override
    public void move(Path source, Path destination) throws IOException {
      moveCount++;
      if (moveCount == 2) {
        throw new IOException("publication denied");
      }
      super.move(source, destination);
    }

    @Override
    public void delete(Path path) throws IOException {
      throw new IOException("staging cleanup denied");
    }
  }
}
