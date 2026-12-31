package com.seed4j.cli.shared.engine.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(Seed4JEngineProperties.class)
class Seed4JEngineConfiguration {

  @Bean
  LazySeed4JEngine lazySeed4JEngine(Seed4JEngineProperties properties) {
    return new LazySeed4JEngine(properties);
  }
}
