package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.cli.shared.engine.infrastructure.Seed4JSourcesUnavailableException;
import com.seed4j.cli.shared.engine.infrastructure.SourceVersionsReader;
import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JDeclaredSource.MavenSource;
import com.seed4j.engine.Seed4JSourceException;
import com.seed4j.engine.Seed4JSourceVersions;
import com.seed4j.engine.Seed4JSourceVersions.LocalSourceVersions;
import com.seed4j.engine.Seed4JSourceVersions.MavenSourceVersions;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;

@Component
class SourcesCommand implements Seed4JCommand, Callable<Integer> {

  private static final int FAILURE = 1;
  private static final String COLUMN_SEPARATOR = "  ";
  private static final SourceRow HEADER = new SourceRow("Source", "Declared", "Latest compatible", "Status");

  private final LazySeed4JEngine engine;
  private final SourceVersionsReader reader;

  public SourcesCommand(LazySeed4JEngine engine, SourceVersionsReader reader) {
    this.engine = engine;
    this.reader = reader;
  }

  @Override
  public CommandSpec spec() {
    CommandSpec spec = CommandSpec.wrapWithoutInspection(this).name(name()).mixinStandardHelpOptions(true);
    spec.usageMessage().description("List the module sources and their available updates");

    return spec;
  }

  @Override
  public String name() {
    return "sources";
  }

  @Override
  public Integer call() {
    List<Seed4JDeclaredSource> sources;
    try {
      sources = engine.declaredSources();
    } catch (Seed4JSourcesUnavailableException e) {
      System.err.println(e.getMessage());
      return FAILURE;
    }

    List<SourceRow> rows;
    try {
      rows = reader.read(sources, engine.resolution()).stream().map(SourcesCommand::row).toList();
    } catch (Seed4JSourceException e) {
      System.err.println("Cannot read the versions of the module sources: " + e.getMessage());
      return FAILURE;
    }

    print(rows);

    return ExitCode.OK;
  }

  private static SourceRow row(Seed4JSourceVersions versions) {
    return switch (versions) {
      case MavenSourceVersions maven -> mavenRow(maven);
      case LocalSourceVersions local -> new SourceRow(local.source().location().toString(), "-", "-", "local");
    };
  }

  private static SourceRow mavenRow(MavenSourceVersions versions) {
    MavenSource source = versions.source();
    return new SourceRow(source.groupId() + ":" + source.artifactId(), versions.declared(), versions.latestCompatible(), status(versions));
  }

  private static String status(MavenSourceVersions versions) {
    if (versions.outdated()) {
      return "update available";
    }

    if (versions.newerIncompatible()) {
      return "up to date (%s needs a newer Seed4J)".formatted(versions.latest());
    }

    return "up to date";
  }

  private static void print(List<SourceRow> rows) {
    List<SourceRow> lines = Stream.concat(Stream.of(HEADER), rows.stream()).toList();
    int sourceWidth = width(lines, SourceRow::source);
    int declaredWidth = width(lines, SourceRow::declared);
    int latestCompatibleWidth = width(lines, SourceRow::latestCompatible);
    lines.forEach(line ->
      System.out.println(
        String.join(
          COLUMN_SEPARATOR,
          padRight(line.source(), sourceWidth),
          padRight(line.declared(), declaredWidth),
          padRight(line.latestCompatible(), latestCompatibleWidth),
          line.status()
        )
      )
    );
  }

  private static int width(List<SourceRow> lines, Function<SourceRow, String> column) {
    return lines.stream().map(column).mapToInt(String::length).max().orElseThrow();
  }

  private static String padRight(String value, int width) {
    return value + " ".repeat(width - value.length());
  }

  private record SourceRow(String source, String declared, String latestCompatible, String status) {}
}
