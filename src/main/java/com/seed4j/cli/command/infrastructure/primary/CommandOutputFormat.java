package com.seed4j.cli.command.infrastructure.primary;

enum CommandOutputFormat {
  TEXT,
  JSON;

  static CommandOutputFormat from(Boolean jsonOption) {
    if (Boolean.TRUE.equals(jsonOption)) {
      return JSON;
    }

    return TEXT;
  }

  boolean json() {
    return this == JSON;
  }
}
