package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.command.domain.moduleset.MissingRequiredModuleSetParameter;
import com.seed4j.cli.command.domain.moduleset.ModuleSetBooleanParameterValue;
import com.seed4j.cli.command.domain.moduleset.ModuleSetDependencyStatus;
import com.seed4j.cli.command.domain.moduleset.ModuleSetDependencyType;
import com.seed4j.cli.command.domain.moduleset.ModuleSetDependencyValidation;
import com.seed4j.cli.command.domain.moduleset.ModuleSetIntegerParameterValue;
import com.seed4j.cli.command.domain.moduleset.ModuleSetParameterValue;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlan;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlanItem;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlanningProblem;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPlanningWarning;
import com.seed4j.cli.command.domain.moduleset.ModuleSetPropertySource;
import com.seed4j.cli.command.domain.moduleset.ModuleSetSlug;
import com.seed4j.cli.command.domain.moduleset.ModuleSetStringParameterValue;
import com.seed4j.cli.command.domain.moduleset.ResolvedModuleSetParameter;
import java.util.List;
import java.util.Optional;

class ApplyModuleSetPlanJsonRenderer {

  String render(ModuleSetPlan plan) {
    return JsonOutputWriter.write(
      new ApplyModuleSetPlanJson(
        JsonOutputWriter.SCHEMA_VERSION,
        plan.valid(),
        plan.projectPath().value().toString(),
        slugs(plan.requestedModules().modules()),
        plan.items().stream().map(ApplyModuleSetPlanJsonRenderer::executionItem).toList(),
        plan.commitMode().enabled() ? "enabled" : "disabled",
        plan.detailedPlanningStatus().notEvaluated() ? "not_evaluated" : "evaluated",
        plan.dependencyValidations().stream().map(ApplyModuleSetPlanJsonRenderer::dependency).toList(),
        plan.resolvedParameters().stream().map(ApplyModuleSetPlanJsonRenderer::parameter).toList(),
        plan.missingRequiredParameters().stream().map(ApplyModuleSetPlanJsonRenderer::missingParameter).toList(),
        plan.problems().stream().map(ApplyModuleSetPlanJsonRenderer::problem).toList(),
        plan
          .warnings()
          .stream()
          .map(warning -> warning(plan, warning))
          .toList()
      )
    );
  }

  private static List<String> slugs(List<ModuleSetSlug> modules) {
    return modules.stream().map(ModuleSetSlug::value).toList();
  }

  private static ExecutionItemJson executionItem(ModuleSetPlanItem item) {
    return new ExecutionItemJson(item.slug().value(), item.reapplied());
  }

  private static DependencyJson dependency(ModuleSetDependencyValidation validation) {
    return new DependencyJson(
      dependencyType(validation.dependency().type()),
      validation.dependency().value(),
      dependencyStatus(validation.status()),
      validation.provider().map(ModuleSetSlug::value),
      slugs(validation.candidates()),
      slugs(validation.requiredBy())
    );
  }

  private static String dependencyType(ModuleSetDependencyType type) {
    return switch (type) {
      case MODULE -> "module";
      case FEATURE -> "feature";
    };
  }

  private static String dependencyStatus(ModuleSetDependencyStatus status) {
    return switch (status) {
      case SATISFIED_BY_HISTORY -> "satisfied_by_history";
      case SATISFIED_BY_REQUESTED_MODULE -> "satisfied_by_requested_module";
      case MISSING -> "missing";
    };
  }

  private static ParameterJson parameter(ResolvedModuleSetParameter parameter) {
    return new ParameterJson(
      parameter.key().value(),
      parameterValue(parameter.value()),
      source(parameter.source()),
      ModulePropertyOptionSpecFactory.toDashedFormat(parameter.key().value())
    );
  }

  private static Object parameterValue(ModuleSetParameterValue value) {
    return switch (value) {
      case ModuleSetStringParameterValue(String stringValue) -> stringValue;
      case ModuleSetIntegerParameterValue(Integer integerValue) -> integerValue;
      case ModuleSetBooleanParameterValue(Boolean booleanValue) -> booleanValue;
    };
  }

  private static String source(ModuleSetPropertySource source) {
    return switch (source) {
      case EXPLICIT_INPUT -> "explicit";
      case PROJECT_HISTORY -> "project_history";
      case DEFAULT -> "default";
    };
  }

  private static MissingParameterJson missingParameter(MissingRequiredModuleSetParameter parameter) {
    return new MissingParameterJson(parameter.key().value(), ModulePropertyOptionSpecFactory.toDashedFormat(parameter.key().value()));
  }

  private static DiagnosticJson problem(ModuleSetPlanningProblem problem) {
    return new DiagnosticJson(
      ApplyModuleSetPlanningProblemRenderer.problemCode(problem),
      ApplyModuleSetPlanningProblemRenderer.problemText(problem)
    );
  }

  private static DiagnosticJson warning(ModuleSetPlan plan, ModuleSetPlanningWarning warning) {
    return new DiagnosticJson(ApplyModuleSetWarningRenderer.code(warning), ApplyModuleSetWarningRenderer.planningMessage(plan, warning));
  }

  record ApplyModuleSetPlanJson(
    int schemaVersion,
    boolean valid,
    String projectPath,
    List<String> requestedModules,
    List<ExecutionItemJson> executionOrder,
    String commitMode,
    String detailedPlanning,
    List<DependencyJson> dependencies,
    List<ParameterJson> parameters,
    List<MissingParameterJson> missingRequiredParameters,
    List<DiagnosticJson> problems,
    List<DiagnosticJson> warnings
  ) {}

  record ExecutionItemJson(String module, boolean reapplied) {}

  record DependencyJson(
    String type,
    String slug,
    String status,
    Optional<String> provider,
    List<String> candidates,
    List<String> requiredBy
  ) {}

  record ParameterJson(String key, Object value, String source, String cliOption) {}

  record MissingParameterJson(String key, String cliOption) {}

  record DiagnosticJson(String code, String message) {}
}
