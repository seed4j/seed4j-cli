package com.seed4j.cli.command.infrastructure.primary;

/**
 * A command needing the modules of the configured sources: replaced by an {@link UnavailableModuleCommand} when they
 * cannot be loaded.
 */
interface Seed4JModuleCommand extends Seed4JCommand {}
