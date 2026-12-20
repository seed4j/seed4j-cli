package com.seed4j.cli.command.infrastructure.primary;

enum ModuleParameterSource {
  EXPLICIT("explicit CLI input", "explicit"),
  PROJECT_HISTORY("project history", "project_history"),
  DEFAULT("default", "default");

  private final String displayLabel;
  private final String code;

  ModuleParameterSource(String displayLabel, String code) {
    this.displayLabel = displayLabel;
    this.code = code;
  }

  String code() {
    return code;
  }

  String displayLabel() {
    return displayLabel;
  }

  boolean projectHistory() {
    return this == PROJECT_HISTORY;
  }
}
