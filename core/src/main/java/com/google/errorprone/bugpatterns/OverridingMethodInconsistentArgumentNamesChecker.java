/*
 * Copyright 2023 The Error Prone Authors.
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

import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.streamSuperMethods;
import static java.util.stream.Collectors.joining;

import com.google.common.collect.ImmutableSet;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.MethodTree;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.util.Name;
import java.util.Optional;

/// A [BugChecker]; see the associated [BugPattern] annotation for details.
@BugPattern(
    summary = "Arguments of overriding method are inconsistent with overridden method.",
    severity = WARNING)
public class OverridingMethodInconsistentArgumentNamesChecker extends BugChecker
    implements MethodTreeMatcher {

  @Override
  public Description matchMethod(MethodTree methodTree, VisitorState state) {
    MethodSymbol methodSymbol = getSymbol(methodTree);
    if (methodSymbol.isVarArgs()) {
      return Description.NO_MATCH;
    }
    Optional<MethodSymbol> superMethod =
        streamSuperMethods(methodSymbol, state.getTypes()).findFirst();
    if (superMethod.isEmpty() || superMethod.get().isVarArgs()) {
      return Description.NO_MATCH;
    }

    ImmutableSet<Name> params = getParamNames(methodSymbol);
    ImmutableSet<Name> superParams = getParamNames(superMethod.get());
    if (superParams.size() != superMethod.get().getParameters().size()) {
      return Description.NO_MATCH;
    }

    for (int i = 0; i < params.size(); i++) {
      Name param = params.asList().get(i);
      Name superParam = superParams.asList().get(i);
      if (!param.equals(superParam) && superParams.contains(param) && params.contains(superParam)) {
        return buildDescription(methodTree).setMessage(getDescription(superMethod.get())).build();
      }
    }

    return Description.NO_MATCH;
  }

  private static ImmutableSet<Name> getParamNames(MethodSymbol methodSymbol) {
    return methodSymbol.getParameters().stream().map(p -> p.name).collect(toImmutableSet());
  }

  /// Provides a violation description with suggested parameter ordering.
  ///
  /// We're not returning a suggested fix as re-ordering is not safe and might break the code.
  public String getDescription(MethodSymbol methodSymbol) {
    return "The parameters of this method are inconsistent with the overridden method."
        + " A consistent order would be: "
        + getSuggestedSignature(methodSymbol);
  }

  private static String getSuggestedSignature(MethodSymbol methodSymbol) {
    return String.format(
        "%s(%s)", methodSymbol.getSimpleName(), getSuggestedParameters(methodSymbol));
  }

  private static String getSuggestedParameters(MethodSymbol methodSymbol) {
    return methodSymbol.getParameters().stream().map(p -> p.name).collect(joining(", "));
  }
}
