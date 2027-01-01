package com.seed4j.cli.command.infrastructure.primary;

import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

final class JsonOutputWriter {

  static final int SCHEMA_VERSION = 1;

  private static final JsonMapper JSON = JsonMapper.builder()
    .disable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
    .enable(SerializationFeature.INDENT_OUTPUT)
    .build();

  private JsonOutputWriter() {}

  static String write(Object document) {
    return JSON.writeValueAsString(document) + '\n';
  }
}
