/*
 * Copyright 2014 The Error Prone Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.errorprone.scanner;

import static com.google.common.collect.ImmutableListMultimap.flatteningToImmutableListMultimap;

import com.google.common.base.Predicate;
import com.google.common.base.Supplier;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Sets;
import com.google.common.collect.Streams;
import com.google.errorprone.BugCheckerInfo;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.ErrorProneOptions;
import com.google.errorprone.ErrorProneOptions.Severity;
import com.google.errorprone.ErrorProneOptions.SeverityOverride;
import com.google.errorprone.ErrorProneOptions.SeverityOverride.BulkOverride;
import com.google.errorprone.ErrorProneOptions.SeverityOverride.CheckSeverity;
import com.google.errorprone.InvalidCommandLineOptionException;
import com.google.errorprone.annotations.CheckReturnValue;
import com.google.errorprone.bugpatterns.BugChecker;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/// Supplies [Scanner]s and provides access to the backing sets of all [BugChecker]s and enabled
/// [BugChecker]s.
public abstract class ScannerSupplier implements Supplier<Scanner> {

  /* Static factory methods and helpers */

  /// Returns a [ScannerSupplier] with a specific list of [BugChecker] classes.
  @SafeVarargs
  public static ScannerSupplier fromBugCheckerClasses(
      Class<? extends BugChecker>... checkerClasses) {
    return fromBugCheckerClasses(Arrays.asList(checkerClasses));
  }

  private static ImmutableMap<String, SeverityLevel> defaultSeverities(
      Iterable<BugCheckerInfo> checkers) {
    ImmutableMap.Builder<String, SeverityLevel> severities = ImmutableMap.builder();
    for (BugCheckerInfo check : checkers) {
      severities.put(check.canonicalName(), check.defaultSeverity());
    }
    return severities.buildOrThrow();
  }

  /// Returns a [ScannerSupplier] with a specific list of [BugChecker] classes.
  public static ScannerSupplier fromBugCheckerClasses(
      Iterable<Class<? extends BugChecker>> checkers) {
    ImmutableList.Builder<BugCheckerInfo> builder = ImmutableList.builder();
    for (Class<? extends BugChecker> checker : checkers) {
      builder.add(BugCheckerInfo.create(checker));
    }
    return fromBugCheckerInfos(builder.build());
  }

  /// Returns a [ScannerSupplier] built from a list of [BugCheckerInfo]s.
  public static ScannerSupplier fromBugCheckerInfos(Iterable<BugCheckerInfo> checkers) {
    ImmutableBiMap<String, BugCheckerInfo> allChecks =
        Streams.stream(checkers)
            .collect(
                ImmutableBiMap.toImmutableBiMap(BugCheckerInfo::canonicalName, checker -> checker));
    return new ScannerSupplierImpl(
        allChecks,
        defaultSeverities(allChecks.values()),
        ImmutableSet.of(),
        ErrorProneFlags.empty());
  }

  /// Returns a [ScannerSupplier] that just returns the [Scanner] that was passed in. Used mostly
  /// for testing. Does not implement any method other than [ScannerSupplier#get()].
  public static ScannerSupplier fromScanner(Scanner scanner) {
    return new InstanceReturningScannerSupplierImpl(scanner);
  }

  /* Instance methods */

  /// Returns a map of check name to [BugCheckerInfo] for all [BugCheckerInfo]s in this
  /// [ScannerSupplier], including disabled ones.
  public abstract ImmutableBiMap<String, BugCheckerInfo> getAllChecks();

  /// Returns the set of [BugCheckerInfo]s that are enabled in this [ScannerSupplier].
  public abstract ImmutableSet<BugCheckerInfo> getEnabledChecks();

  public abstract ImmutableMap<String, SeverityLevel> severities();

  protected abstract ImmutableSet<String> disabled();

  protected Set<String> enabled() {
    return Sets.difference(getAllChecks().keySet(), disabled());
  }

  public abstract ErrorProneFlags getFlags();

  /// Applies options to this [ScannerSupplier].
  ///
  /// Command-line options to override check severities are applied in command-line order and may do
  /// any of the following:
  ///
  /// - Enable a check that is currently off
  /// - Disable a check that is currently on
  /// - Change the severity of a check that is on, promoting a warning to an error or demoting an
  ///   error to a warning
  ///
  /// @param errorProneOptions an [ErrorProneOptions] object that encapsulates the overrides for
  ///   this compilation
  /// @throws InvalidCommandLineOptionException if an explicit override attempts to disable a
  ///   non-disableable check or demote a non-disableable error to a warning
  @CheckReturnValue
  public ScannerSupplier applyOverrides(ErrorProneOptions errorProneOptions) {
    ImmutableList<SeverityOverride> severityOverrides = errorProneOptions.severityOverrides();
    if (severityOverrides.isEmpty() && errorProneOptions.getFlags().isEmpty()) {
      return this;
    }

    // Initialize result allChecks map and enabledChecks set with current state of this Supplier.
    ImmutableBiMap<String, BugCheckerInfo> checks = getAllChecks();
    Map<String, SeverityLevel> severities = new LinkedHashMap<>(severities());
    Set<String> disabled = new HashSet<>(disabled());
    Map<String, String> flagsMap = new HashMap<>(getFlags().getFlagsMap());

    ImmutableListMultimap<String, BugCheckerInfo> checksByAllNames =
        checks.values().stream()
            .collect(flatteningToImmutableListMultimap(x -> x, c -> c.allNames().stream()))
            .inverse();

    for (SeverityOverride override : severityOverrides) {
      switch (override) {
        case BulkOverride.ALL_DISABLED_CHECKS_AS_WARNINGS -> {
          disabled.forEach(c -> severities.put(c, SeverityLevel.WARNING));
          disabled.clear();
        }
        case BulkOverride.ALL_ERRORS_AS_WARNINGS ->
            checks.values().stream()
                .filter(c ->
                    !disabled.contains(c.canonicalName())
                        && severities.get(c.canonicalName()) == SeverityLevel.ERROR
                        && (c.disableable() || c.defaultSeverity() != SeverityLevel.ERROR))
                .forEach(c -> severities.put(c.canonicalName(), SeverityLevel.WARNING));
        case BulkOverride.ALL_SUGGESTIONS_AS_WARNINGS ->
            checks.values().stream()
                .filter(c ->
                    !disabled.contains(c.canonicalName())
                        && severities.get(c.canonicalName()) == SeverityLevel.SUGGESTION)
                .forEach(c -> severities.put(c.canonicalName(), SeverityLevel.WARNING));
        case BulkOverride.DISABLE_ALL_WARNINGS ->
            checks.values().stream()
                .filter(c ->
                    c.disableable()
                        && !disabled.contains(c.canonicalName())
                        && severities.get(c.canonicalName()) == SeverityLevel.WARNING)
                .forEach(c -> {
                  severities.remove(c.canonicalName());
                  disabled.add(c.canonicalName());
                });
        case BulkOverride.DISABLE_ALL_CHECKS ->
            checks.values().stream()
                .filter(BugCheckerInfo::disableable)
                .forEach(c -> {
                  severities.remove(c.canonicalName());
                  disabled.add(c.canonicalName());
                });
        case CheckSeverity(String checkName, Severity newSeverity) -> {
          if (!checksByAllNames.containsKey(checkName)) {
            if (errorProneOptions.ignoreUnknownChecks()) {
              continue;
            }
            throw new InvalidCommandLineOptionException(checkName + " is not a valid checker name");
          }
          for (BugCheckerInfo check : checksByAllNames.get(checkName)) {
            switch (newSeverity) {
              case OFF -> {
                if (!check.disableable()) {
                  throw new InvalidCommandLineOptionException(
                      check.canonicalName() + " may not be disabled");
                }
                severities.remove(check.canonicalName());
                disabled.add(check.canonicalName());
              }
              case DEFAULT -> {
                severities.put(check.canonicalName(), check.defaultSeverity());
                disabled.remove(check.canonicalName());
              }
              case WARN -> {
                // Demoting an enabled check from an error to a warning is a form of disabling
                if (!disabled.contains(check.canonicalName())
                    && !check.disableable()
                    && check.defaultSeverity() == SeverityLevel.ERROR) {
                  throw new InvalidCommandLineOptionException(
                      check.canonicalName()
                          + " is not disableable and may not be demoted to a warning");
                }
                severities.put(check.canonicalName(), SeverityLevel.WARNING);
                disabled.remove(check.canonicalName());
              }
              case ERROR -> {
                severities.put(check.canonicalName(), SeverityLevel.ERROR);
                disabled.remove(check.canonicalName());
              }
            }
          }
        }
      }
    }

    flagsMap.putAll(errorProneOptions.getFlags().getFlagsMap());

    return new ScannerSupplierImpl(
        checks,
        ImmutableMap.copyOf(severities),
        ImmutableSet.copyOf(disabled),
        ErrorProneFlags.fromMap(flagsMap));
  }

  /// Composes this [ScannerSupplier] with the `other` [ScannerSupplier]. The set of checks that are
  /// turned on is the intersection of the checks on in `this` and `other`.
  @CheckReturnValue
  public ScannerSupplier plus(ScannerSupplier other) {
    HashBiMap<String, BugCheckerInfo> combinedAllChecks = HashBiMap.create(this.getAllChecks());
    other
        .getAllChecks()
        .forEach((k, v) -> {
          BugCheckerInfo existing = combinedAllChecks.putIfAbsent(k, v);
          if (existing != null
              && !existing.checkerClass().getName().contentEquals(v.checkerClass().getName())) {
            throw new IllegalArgumentException(
                String.format(
                    "Cannot combine scanner suppliers with different implementations of"
                        + " '%s': %s, %s",
                    k, v.checkerClass().getName(), existing.checkerClass().getName()));
          }
        });
    HashMap<String, SeverityLevel> combinedSeverities = new LinkedHashMap<>(this.severities());
    other
        .severities()
        .forEach((k, v) -> {
          SeverityLevel existing = combinedSeverities.putIfAbsent(k, v);
          if (existing != null && !existing.equals(v)) {
            throw new IllegalArgumentException(
                String.format(
                    "Cannot combine scanner suppliers with different severities for"
                        + " '%s': %s, %s",
                    k, v, existing));
          }
        });
    ImmutableSet<String> disabled =
        Sets.difference(combinedAllChecks.keySet(), Sets.union(enabled(), other.enabled()))
            .immutableCopy();
    ErrorProneFlags combinedFlags = this.getFlags().plus(other.getFlags());
    return new ScannerSupplierImpl(
        ImmutableBiMap.copyOf(combinedAllChecks),
        ImmutableMap.copyOf(combinedSeverities),
        disabled,
        combinedFlags);
  }

  /// Filters this [ScannerSupplier] based on the provided predicate. Returns a [ScannerSupplier]
  /// with only the checks enabled that satisfy the predicate.
  @CheckReturnValue
  public ScannerSupplier filter(Predicate<? super BugCheckerInfo> predicate) {
    ImmutableSet<String> disabled =
        getAllChecks().values().stream()
            .filter(bci -> disabled().contains(bci.canonicalName()) || !predicate.test(bci))
            .map(BugCheckerInfo::canonicalName)
            .collect(ImmutableSet.toImmutableSet());
    return new ScannerSupplierImpl(getAllChecks(), severities(), disabled, getFlags());
  }
}
