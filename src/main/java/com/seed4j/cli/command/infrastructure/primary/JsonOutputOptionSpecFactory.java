package com.seed4j.cli.command.infrastructure.primary;

import picocli.CommandLine.Model.OptionSpec;

class JsonOutputOptionSpecFactory {

  static final String OPTION_NAME = "--json";

  OptionSpec create(String description) {
    return OptionSpec.builder(OPTION_NAME).description(description).type(Boolean.class).build();
  }
}
