package com.seed4j.cli.command.infrastructure.primary;

import com.seed4j.cli.shared.error.domain.Assert;
import java.util.List;
import java.util.Optional;

record ApplyModuleDependencyStatus(StatusKind kind, String moduleSlug, List<String> candidates) {
  ApplyModuleDependencyStatus {
    candidates = List.copyOf(candidates);
  }

  static ApplyModuleDependencyStatus alreadyApplied() {
    return new ApplyModuleDependencyStatus(StatusKind.ALREADY_APPLIED, "", List.of());
  }

  static ApplyModuleDependencyStatus pending() {
    return new ApplyModuleDependencyStatus(StatusKind.PENDING, "", List.of());
  }

  static ApplyModuleDependencyStatus satisfiedBy(String moduleSlug) {
    return new ApplyModuleDependencyStatus(StatusKind.SATISFIED_BY, moduleSlug, List.of());
  }

  static ApplyModuleDependencyStatus pendingChoice(List<String> candidates) {
    Assert.notEmpty("candidates", candidates);

    return new ApplyModuleDependencyStatus(StatusKind.PENDING_CHOICE, "", candidates);
  }

  boolean satisfied() {
    return switch (kind) {
      case ALREADY_APPLIED, SATISFIED_BY -> true;
      case PENDING, PENDING_CHOICE -> false;
    };
  }

  String displayLabel() {
    return switch (kind) {
      case ALREADY_APPLIED -> "already applied";
      case PENDING -> "pending";
      case SATISFIED_BY -> "satisfied by " + moduleSlug;
      case PENDING_CHOICE -> "pending choice: " + String.join(", ", candidates);
    };
  }

  String code() {
    return switch (kind) {
      case ALREADY_APPLIED -> "already_applied";
      case PENDING -> "pending";
      case SATISFIED_BY -> "satisfied_by";
      case PENDING_CHOICE -> "pending_choice";
    };
  }

  Optional<String> provider() {
    return switch (kind) {
      case SATISFIED_BY -> Optional.of(moduleSlug);
      case ALREADY_APPLIED, PENDING, PENDING_CHOICE -> Optional.empty();
    };
  }

  ApplyModulePlanItemMarker planMarker() {
    return switch (kind) {
      case ALREADY_APPLIED, SATISFIED_BY -> ApplyModulePlanItemMarker.RESOLVED;
      case PENDING, PENDING_CHOICE -> ApplyModulePlanItemMarker.PENDING;
    };
  }

  private enum StatusKind {
    ALREADY_APPLIED,
    PENDING,
    SATISFIED_BY,
    PENDING_CHOICE,
  }
}
