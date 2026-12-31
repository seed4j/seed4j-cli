package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.api.moduledependency.Seed4JLandscapeDependency;
import com.seed4j.api.resource.Seed4JModuleResource;
import com.seed4j.cli.command.application.DistributionMetadataApplicationService;
import com.seed4j.cli.shared.engine.infrastructure.LazySeed4JEngine;
import com.seed4j.engine.catalog.Seed4JModulesResources;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;

@Component
class ListModulesCommand implements Seed4JModuleCommand, Callable<Integer> {

  private static final int MAX_DEPENDENCIES_COLUMN_WIDTH = 60;
  private static final String COLUMN_SEPARATOR = "  ";

  private final LazySeed4JEngine modules;
  private final DistributionMetadataApplicationService distribution;

  public ListModulesCommand(LazySeed4JEngine modules, DistributionMetadataApplicationService distribution) {
    this.modules = modules;
    this.distribution = distribution;
  }

  @Override
  public CommandSpec spec() {
    CommandSpec spec = CommandSpec.wrapWithoutInspection(this).name("list");
    spec.usageMessage().description("List available seed4j modules and their dependencies");

    return spec;
  }

  @Override
  public String name() {
    return "list";
  }

  @Override
  public Integer call() {
    Seed4JModulesResources modulesResources = modules.engine().modules();
    List<Seed4JModuleResource> sortedModules = modulesResources
      .stream()
      .filter(module -> distribution.metadata().moduleAvailability().available(module.slug().get()))
      .sorted(byModuleSlug())
      .toList();
    Set<String> visibleModuleSlugs = sortedModules
      .stream()
      .map(moduleResource -> moduleResource.slug().get())
      .collect(Collectors.toUnmodifiableSet());
    List<ListModuleRow> rows = sortedModules
      .stream()
      .map(moduleResource -> toRow(moduleResource, visibleModuleSlugs, modulesResources))
      .toList();
    System.out.printf("Available seed4j modules (%s):%n", rows.size());
    ListColumnsLayout columnsLayout = ListColumnsLayout.from(rows);
    printHeader(columnsLayout);
    rows.forEach(row -> printRow(row, columnsLayout));

    return ExitCode.OK;
  }

  private static Comparator<Seed4JModuleResource> byModuleSlug() {
    return Comparator.comparing(moduleResource -> moduleResource.slug().get());
  }

  private static ListModuleRow toRow(
    Seed4JModuleResource moduleResource,
    Set<String> visibleModuleSlugs,
    Seed4JModulesResources modulesResources
  ) {
    return new ListModuleRow(
      moduleResource.slug().get(),
      dependenciesText(moduleResource, visibleModuleSlugs),
      moduleResource.apiDoc().operation().get(),
      modulesResources.source(moduleResource.slug()).value()
    );
  }

  private static String dependenciesText(Seed4JModuleResource moduleResource, Set<String> visibleModuleSlugs) {
    List<String> dependencies = moduleResource
      .organization()
      .dependencies()
      .stream()
      .map(dependency -> dependencyToken(dependency, visibleModuleSlugs))
      .toList();
    return dependencies.isEmpty() ? "-" : String.join(", ", dependencies);
  }

  private static String dependencyToken(Seed4JLandscapeDependency dependency, Set<String> visibleModuleSlugs) {
    return switch (dependency.type()) {
      case MODULE -> moduleDependencyToken(dependency.slug().get(), visibleModuleSlugs);
      case FEATURE -> "feature:" + dependency.slug().get();
    };
  }

  private static String moduleDependencyToken(String moduleSlug, Set<String> visibleModuleSlugs) {
    if (!visibleModuleSlugs.contains(moduleSlug)) {
      return "module:" + moduleSlug + " (hidden)";
    }

    return "module:" + moduleSlug;
  }

  private static void printHeader(ListColumnsLayout columnsLayout) {
    System.out.printf(
      "  %s%s%s%s%s%s%s%n",
      padRight("Module", columnsLayout.moduleWidth()),
      COLUMN_SEPARATOR,
      padRight("Dependencies", columnsLayout.dependenciesWidth()),
      COLUMN_SEPARATOR,
      padRight("Description", columnsLayout.descriptionWidth()),
      COLUMN_SEPARATOR,
      "Source"
    );
  }

  private static void printRow(ListModuleRow row, ListColumnsLayout columnsLayout) {
    List<String> wrappedDependencies = wrapDependencies(row.dependencies(), columnsLayout.dependenciesWidth());
    System.out.printf(
      "  %s%s%s%s%s%s%s%n",
      padRight(row.module(), columnsLayout.moduleWidth()),
      COLUMN_SEPARATOR,
      padRight(wrappedDependencies.getFirst(), columnsLayout.dependenciesWidth()),
      COLUMN_SEPARATOR,
      padRight(row.description(), columnsLayout.descriptionWidth()),
      COLUMN_SEPARATOR,
      row.source()
    );

    for (int index = 1; index < wrappedDependencies.size(); index++) {
      System.out.printf(
        "  %s%s%s%s%n",
        padRight("", columnsLayout.moduleWidth()),
        COLUMN_SEPARATOR,
        padRight(wrappedDependencies.get(index), columnsLayout.dependenciesWidth()),
        COLUMN_SEPARATOR
      );
    }
  }

  private static List<String> wrapDependencies(String dependencies, int width) {
    DependencyLines lines = new DependencyLines(width);
    for (String dependency : dependencies.split(", ")) {
      lines.append(dependency);
    }
    return lines.finish();
  }

  private static final class DependencyLines {

    private final int width;
    private final List<String> completed = new ArrayList<>();
    private String current = "";

    private DependencyLines(int width) {
      this.width = width;
    }

    private void append(String dependency) {
      String candidate = current.isEmpty() ? dependency : current + ", " + dependency;
      if (candidate.length() <= width) {
        current = candidate;
        return;
      }
      if (!current.isEmpty()) {
        completed.add(current);
      }
      List<String> chunks = hardWrapToken(dependency, width);
      completed.addAll(chunks.subList(0, chunks.size() - 1));
      current = chunks.getLast();
    }

    private static List<String> hardWrapToken(String token, int width) {
      List<String> chunks = new ArrayList<>();
      for (int start = 0; start < token.length(); start += width) {
        int end = Math.min(start + width, token.length());
        chunks.add(token.substring(start, end));
      }

      return chunks;
    }

    private List<String> finish() {
      completed.add(current);
      return completed;
    }
  }

  private static String padRight(String value, int width) {
    int spaces = Math.max(0, width - value.length());
    return value + " ".repeat(spaces);
  }

  private record ListModuleRow(String module, String dependencies, String description, String source) {}

  private record ListColumnsLayout(int moduleWidth, int dependenciesWidth, int descriptionWidth) {
    private static ListColumnsLayout from(List<ListModuleRow> rows) {
      int moduleWidth = Math.max("Module".length(), rows.stream().map(ListModuleRow::module).mapToInt(String::length).max().orElse(0));
      int dependenciesNaturalWidth = Math.max(
        "Dependencies".length(),
        rows.stream().map(ListModuleRow::dependencies).mapToInt(String::length).max().orElse(0)
      );
      int dependenciesWidth = Math.min(dependenciesNaturalWidth, MAX_DEPENDENCIES_COLUMN_WIDTH);
      int descriptionWidth = Math.max(
        "Description".length(),
        rows.stream().map(ListModuleRow::description).mapToInt(String::length).max().orElse(0)
      );

      return new ListColumnsLayout(moduleWidth, dependenciesWidth, descriptionWidth);
    }
  }
}
