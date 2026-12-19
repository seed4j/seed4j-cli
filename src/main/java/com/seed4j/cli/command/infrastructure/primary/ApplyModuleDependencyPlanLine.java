package com.seed4j.cli.command.infrastructure.primary;

record ApplyModuleDependencyPlanLine(String type, String slug, ApplyModuleDependencyStatus status) {
  String dependency() {
    return type + ":" + slug;
  }
}
