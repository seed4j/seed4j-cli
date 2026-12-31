package com.seed4j.cli.shared.engine.infrastructure;

import com.seed4j.engine.Seed4JDeclaredSource;
import com.seed4j.engine.Seed4JSourceVersions;
import com.seed4j.engine.Seed4JSourcesResolution;
import java.util.List;

/**
 * Reads the declared, latest and latest compatible versions of the Maven module sources, without loading their modules.
 */
@FunctionalInterface
public interface SourceVersionsReader {
  List<Seed4JSourceVersions> read(List<Seed4JDeclaredSource> sources, Seed4JSourcesResolution resolution);
}
