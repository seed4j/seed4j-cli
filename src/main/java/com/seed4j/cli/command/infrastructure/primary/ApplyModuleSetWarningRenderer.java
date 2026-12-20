package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.command.domain.moduleset.DirtyModuleSetGitWorktree;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlan;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlanningWarning;

final class ApplyModuleSetWarningRenderer {

  private static final String PLANNING_CONSEQUENCE =
    "module commits in a later execution can include or be affected by pre-existing changes. This plan is read-only; no modules will be applied.";
  private static final String EXECUTION_CONSEQUENCE =
    "module commits can include or be affected by pre-existing changes. Execution will continue automatically.";

  String planning(ModuleSetPlan plan) {
    return render(plan, PLANNING_CONSEQUENCE);
  }

  String execution(ModuleSetPlan plan) {
    return render(plan, EXECUTION_CONSEQUENCE);
  }

  private static String render(ModuleSetPlan plan, String consequence) {
    StringBuilder output = new StringBuilder();
    for (ModuleSetPlanningWarning warning : plan.warnings()) {
      output
        .append("WARNING: ")
        .append(message(plan, warning, consequence))
        .append('\n');
    }
    return output.toString();
  }

  static String planningMessage(ModuleSetPlan plan, ModuleSetPlanningWarning warning) {
    return message(plan, warning, PLANNING_CONSEQUENCE);
  }

  private static String message(ModuleSetPlan plan, ModuleSetPlanningWarning warning, String consequence) {
    return switch (warning) {
      case DirtyModuleSetGitWorktree _ -> "Git worktree " + plan.projectPath().value() + " is dirty; " + consequence;
    };
  }

  static String code(ModuleSetPlanningWarning warning) {
    return switch (warning) {
      case DirtyModuleSetGitWorktree _ -> "dirty_git_worktree";
    };
  }
}
