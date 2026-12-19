package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.module.domain.landscape.Seed4JLandscapeDependency;
import com.seed4j.module.domain.resource.Seed4JModuleResource;
import java.util.List;
import java.util.Optional;
import java.util.Set;

class ListModulesJsonRenderer {

  String render(List<Seed4JModuleResource> modules, Set<String> visibleModuleSlugs) {
    return JsonOutputWriter.write(
      new ModulesListJson(
        JsonOutputWriter.SCHEMA_VERSION,
        modules
          .stream()
          .map(module -> moduleJson(module, visibleModuleSlugs))
          .toList()
      )
    );
  }

  private static ModuleJson moduleJson(Seed4JModuleResource module, Set<String> visibleModuleSlugs) {
    return new ModuleJson(
      module.slug().get(),
      module.apiDoc().operation().get(),
      module
        .organization()
        .feature()
        .map(feature -> feature.get()),
      module
        .organization()
        .dependencies()
        .stream()
        .map(dependency -> dependencyJson(dependency, visibleModuleSlugs))
        .toList()
    );
  }

  private static DependencyJson dependencyJson(Seed4JLandscapeDependency dependency, Set<String> visibleModuleSlugs) {
    String slug = dependency.slug().get();
    return switch (dependency.type()) {
      case MODULE -> new DependencyJson("module", slug, !visibleModuleSlugs.contains(slug));
      case FEATURE -> new DependencyJson("feature", slug, false);
    };
  }

  record ModulesListJson(int schemaVersion, List<ModuleJson> modules) {}

  record ModuleJson(String slug, String description, Optional<String> feature, List<DependencyJson> dependencies) {}

  record DependencyJson(String type, String slug, boolean hidden) {}
}
