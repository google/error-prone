/*
 * Copyright 2020 The Error Prone Authors.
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

package com.google.errorprone.bugpatterns;

import static com.google.common.base.Ascii.isUpperCase;
import static com.google.common.base.Ascii.toUpperCase;
import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.errorprone.BugPattern.LinkType.CUSTOM;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.fixes.SuggestedFix.emptyFix;
import static com.google.errorprone.fixes.SuggestedFixes.renameClassWithUses;
import static com.google.errorprone.fixes.SuggestedFixes.renameMethodWithInvocations;
import static com.google.errorprone.fixes.SuggestedFixes.renameVariable;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.matchers.JUnitMatchers.JUNIT4_IGNORE_ANNOTATION;
import static com.google.errorprone.matchers.JUnitMatchers.TEST_CASE;
import static com.google.errorprone.util.ASTHelpers.annotationsAmong;
import static com.google.errorprone.util.ASTHelpers.canBeRemoved;
import static com.google.errorprone.util.ASTHelpers.findSuperMethods;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.hasAnnotation;
import static com.google.errorprone.util.ASTHelpers.isStatic;
import static java.util.stream.Collectors.joining;
import static javax.lang.model.element.ElementKind.BINDING_VARIABLE;
import static javax.lang.model.element.ElementKind.EXCEPTION_PARAMETER;
import static javax.lang.model.element.ElementKind.LOCAL_VARIABLE;
import static javax.lang.model.element.ElementKind.RESOURCE_VARIABLE;

import com.google.common.base.CaseFormat;
import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.bugpatterns.argumentselectiondefects.NamedParameterComment;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.suppliers.Supplier;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.util.Name;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import org.safere.Pattern;

/// Flags a few ways in which member names may violate the style guide.
@BugPattern(
    severity = WARNING,
    summary = "Methods and non-static variables should be named in lowerCamelCase",
    altNames = {"MemberName"},
    linkType = CUSTOM,
    link = "https://google.github.io/styleguide/javaguide.html#s5.2-specific-identifier-names")
public final class IdentifierName extends BugChecker
    implements ClassTreeMatcher, MethodTreeMatcher, VariableTreeMatcher {
  private static final Supplier<ImmutableSet<Name>> EXEMPTED_CLASS_ANNOTATIONS =
      VisitorState.memoize(s ->
          Stream.of("org.robolectric.annotation.Implements")
              .map(s::getName)
              .collect(toImmutableSet()));

  private static final Supplier<ImmutableSet<Name>> EXEMPTED_METHOD_ANNOTATIONS =
      VisitorState.memoize(s ->
          Stream.of(
                  "com.pholser.junit.quickcheck.Property",
                  "com.google.caliper.Benchmark",
                  "com.google.caliper.api.Macrobenchmark",
                  "com.google.caliper.api.Footprint")
              .map(s::getName)
              .collect(toImmutableSet()));

  private static final String STATIC_VARIABLE_FINDING =
      "Static variables should be named in UPPER_SNAKE_CASE if deeply immutable or lowerCamelCase"
          + " if not";

  private static final String INITIALISM_DETAIL =
      ", with acronyms treated as words"
          + " (https://google.github.io/styleguide/javaguide.html#s5.3-camel-case)";

  private final IdentifierNames identifierNames;

  @Inject
  IdentifierName(IdentifierNames identifierNames) {
    this.identifierNames = identifierNames;
  }

  @Override
  public Description matchClass(ClassTree tree, VisitorState state) {
    ClassSymbol symbol = getSymbol(tree);
    String name = tree.getSimpleName().toString();
    if (name.isEmpty()) {
      // The name can be empty for enum member declarations, which are desugared early to class
      // declarations.
      return NO_MATCH;
    }
    // Per javax.management.JMX.isMXBeanInterface, a public interface whose name ends with "MXBean"
    // is an MXBean interface.
    boolean isMxBean =
        name.endsWith("MXBean")
            && symbol.getKind() == ElementKind.INTERFACE
            && symbol.getModifiers().contains(Modifier.PUBLIC);
    String nameToCheck = name;
    if (isMxBean) {
      nameToCheck = name.substring(0, name.length() - "MXBean".length());
    }
    if (nameToCheck.isEmpty() || identifierNames.isConformantTypeName(nameToCheck)) {
      return NO_MATCH;
    }
    String renamed = suggestedRename(symbol, nameToCheck);
    String suggested = identifierNames.fixInitialismsIfNeeded(renamed);
    boolean fixable = canBeRemoved(symbol);
    String diagnostic =
        "Classes should be named in UpperCamelCase"
            + (suggested.equals(renamed) ? "" : INITIALISM_DETAIL);
    if (isMxBean) {
      suggested += "MXBean";
    }
    return buildDescription(tree)
        .setMessage(buildMessage(diagnostic, suggested, name, fixable))
        .addFix(
            fixable && !suggested.equals(name)
                ? renameClassWithUses(tree, suggested, state)
                : emptyFix())
        .build();
  }

  @Override
  public Description matchMethod(MethodTree tree, VisitorState state) {
    MethodSymbol symbol = getSymbol(tree);
    if (!annotationsAmong(symbol.owner, EXEMPTED_CLASS_ANNOTATIONS.get(state), state).isEmpty()) {
      return NO_MATCH;
    }
    if (!annotationsAmong(symbol, EXEMPTED_METHOD_ANNOTATIONS.get(state), state).isEmpty()) {
      return NO_MATCH;
    }
    if (hasTestAnnotation(symbol)) {
      return NO_MATCH;
    }
    // It is a surprisingly common error to replace @Test with @Ignore to ignore a test.
    if (hasAnnotation(symbol, JUNIT4_IGNORE_ANNOTATION, state)) {
      return NO_MATCH;
    }
    if (!findSuperMethods(symbol, state.getTypes()).isEmpty()) {
      return NO_MATCH;
    }
    if (tree.getModifiers().getFlags().contains(Modifier.NATIVE)) {
      return NO_MATCH;
    }
    // JUnitParams reflectively accesses methods starting with "parametersFor" to provide parameters
    // for tests (which may then contain underscores).
    if (symbol.getSimpleName().toString().startsWith("parametersFor")) {
      return NO_MATCH;
    }
    if (TEST_CASE.matches(tree, state)) {
      return NO_MATCH;
    }
    String name = tree.getName().toString();
    if (isConformant(symbol, name)) {
      return NO_MATCH;
    }
    String renamed = suggestedRename(symbol, name);
    String suggested = IdentifierNames.fixInitialisms(renamed);
    boolean fixable = canBeRemoved(symbol, state);
    String diagnostic =
        "Methods and non-static variables should be named in lowerCamelCase"
            + (suggested.equals(renamed) ? "" : INITIALISM_DETAIL)
            + ", but "
            + symbol.getSimpleName()
            + " is not";
    return buildDescription(tree)
        .setMessage(buildMessage(diagnostic, suggested, name, fixable))
        .addFix(
            fixable && !suggested.equals(name)
                ? renameMethodWithInvocations(tree, suggested, state)
                : emptyFix())
        .build();
  }

  private static boolean hasTestAnnotation(MethodSymbol symbol) {
    return symbol.getRawAttributes().stream()
        .anyMatch(c -> c.type.tsym.getSimpleName().toString().contains("Test"));
  }

  @Override
  public Description matchVariable(VariableTree tree, VisitorState state) {
    VarSymbol symbol = getSymbol(tree);
    String name = tree.getName().toString();
    if (symbol.owner instanceof MethodSymbol methodSymbol
        && symbol.getKind() == ElementKind.PARAMETER
        && !(state.getPath().getParentPath().getLeaf() instanceof LambdaExpressionTree)) {
      int index = methodSymbol.getParameters().indexOf(symbol);
      var maybeSuper = ASTHelpers.streamSuperMethods(methodSymbol, state.getTypes()).findFirst();
      if (maybeSuper.isPresent()) {
        var superMethod = maybeSuper.get();
        if (NamedParameterComment.containsSyntheticParameterName(superMethod)) {
          return NO_MATCH;
        }
        if (index >= 0
            && index < superMethod.getParameters().size()
            && superMethod.getParameters().get(index).getSimpleName().contentEquals(name)) {
          return NO_MATCH;
        }
      }
    }
    // Try to avoid dual-matching with ConstantCaseForConstants.
    if (isConformantStaticVariableName(name) && !symbol.isStatic()) {
      return NO_MATCH;
    }
    if (isConformant(symbol, name)) {
      return NO_MATCH;
    }
    if (EXEMPTED_VARIABLE_NAMES.contains(name)) {
      return NO_MATCH;
    }
    String renamed = suggestedRename(symbol, name);
    // Skip fixInitialisms if we suggested a conformant static name (UPPER_SNAKE_CASE)
    // to avoid mangling it (e.g. JSON_KEY_SCHEMA -> JsoN_KeY_Schema).
    String suggested =
        isConformantStaticVariableName(renamed) ? renamed : IdentifierNames.fixInitialisms(renamed);
    boolean fixable = canBeRenamed(symbol);
    String diagnostic =
        (isStaticVariable(symbol) ? STATIC_VARIABLE_FINDING : message())
            + (suggested.equals(renamed) ? "" : INITIALISM_DETAIL)
            + ", but "
            + symbol.getSimpleName()
            + " is not";
    return buildDescription(tree)
        .setMessage(buildMessage(diagnostic, suggested, name, fixable))
        .addFix(
            fixable && !suggested.equals(name)
                ? renameVariable(tree, suggested, state)
                : emptyFix())
        .build();
  }

  private static final ImmutableSet<String> EXEMPTED_VARIABLE_NAMES =
      ImmutableSet.of("serialVersionUID");

  private static String suggestedRename(Symbol symbol, String name) {
    // Strip '$' to suggest a compliant name.
    String cleanName = stripDollarSigns(name);
    if (cleanName.isEmpty()) {
      // If the name consists only of '$', we can't infer the intended case format, so we return
      // the original name.
      return name;
    }
    CaseFormat targetFormat = targetFormat(symbol, cleanName);
    // Use cleanName to detect the intended case format.
    if (UPPER_UNDERSCORE_PATTERN.matcher(cleanName).matches()) {
      return CaseFormat.UPPER_UNDERSCORE.to(targetFormat, cleanName);
    }
    if (LOWER_UNDERSCORE_PATTERN.matcher(cleanName).matches()) {
      return CaseFormat.LOWER_UNDERSCORE.to(targetFormat, cleanName);
    }
    // If we get this far, it's likely a mixture of lower camelcase and underscores.
    CaseFormat segmentSourceFormat =
        (targetFormat == CaseFormat.UPPER_CAMEL) ? CaseFormat.UPPER_CAMEL : CaseFormat.LOWER_CAMEL;
    String upperCamel =
        UNDERSCORE_SPLITTER
            .splitToStream(cleanName)
            .map(c -> segmentSourceFormat.to(CaseFormat.UPPER_CAMEL, c))
            .collect(joining(""));
    if (targetFormat == CaseFormat.UPPER_CAMEL) {
      return isUpperCase(upperCamel.charAt(0))
          ? upperCamel
          : toUpperCase(upperCamel.charAt(0)) + upperCamel.substring(1);
    }
    return CaseFormat.UPPER_CAMEL.to(targetFormat, upperCamel);
  }

  private static CaseFormat targetFormat(Symbol symbol, String cleanName) {
    if (symbol instanceof ClassSymbol) {
      return CaseFormat.UPPER_CAMEL;
    }
    if (isStaticVariable(symbol)
        && (UPPER_UNDERSCORE_PATTERN.matcher(cleanName).matches()
            || LOWER_UNDERSCORE_PATTERN.matcher(cleanName).matches())) {
      return CaseFormat.UPPER_UNDERSCORE;
    }
    return CaseFormat.LOWER_CAMEL;
  }

  private static String stripDollarSigns(String name) {
    return name.replace("$", "");
  }

  private static boolean canBeRenamed(Symbol symbol) {
    return symbol.isPrivate() || LOCAL_VARIABLE_KINDS.contains(symbol.getKind());
  }

  private static final ImmutableSet<ElementKind> LOCAL_VARIABLE_KINDS =
      ImmutableSet.of(LOCAL_VARIABLE, RESOURCE_VARIABLE, EXCEPTION_PARAMETER, BINDING_VARIABLE);

  private static boolean isConformant(Symbol symbol, String name) {
    if (isStaticVariable(symbol) && isConformantStaticVariableName(name)) {
      return true;
    }
    if (name.isEmpty()) {
      return true;
    }
    return IdentifierNames.isConformantLowerCamelName(name);
  }

  private static boolean isConformantStaticVariableName(String name) {
    return UPPER_UNDERSCORE_PATTERN.matcher(name).matches();
  }

  private static boolean isStaticVariable(Symbol symbol) {
    return symbol instanceof VarSymbol && isStatic(symbol);
  }

  // Strict patterns for compliance check (disallows '$').
  private static final Pattern LOWER_UNDERSCORE_PATTERN = Pattern.compile("[a-z0-9_]+");
  private static final Pattern UPPER_UNDERSCORE_PATTERN = Pattern.compile("[A-Z0-9_]+");
  private static final Splitter UNDERSCORE_SPLITTER = Splitter.on('_');

  private static String buildMessage(
      String diagnostic, String suggested, String name, boolean fixable) {
    return fixable || suggested.equals(name)
        ? diagnostic
        : diagnostic + String.format("; did you mean '%s'?", suggested);
  }
}
