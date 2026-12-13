/*
 * Copyright 2019 The Error Prone Authors.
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

import static com.google.errorprone.fixes.SuggestedFixes.qualifyType;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.anything;
import static com.google.errorprone.matchers.Matchers.isSubtypeOf;
import static com.google.errorprone.matchers.Matchers.not;
import static com.google.errorprone.matchers.Matchers.nothing;
import static com.google.errorprone.matchers.method.MethodMatchers.constructor;
import static com.google.errorprone.matchers.method.MethodMatchers.instanceMethod;
import static com.google.errorprone.matchers.method.MethodMatchers.staticMethod;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.hasImplicitType;
import static com.google.errorprone.util.ASTHelpers.methodCanBeOverridden;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.SeverityLevel;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.type.TypeKind;

/// Flags methods which return mutable collections from some code paths, but immutable ones from
/// others.
@BugPattern(
    summary =
        "This method returns both mutable and immutable collections or maps from different "
            + "paths. This may be confusing for users of the method.",
    severity = SeverityLevel.WARNING)
public final class MixedMutabilityReturnType extends BugChecker
    implements CompilationUnitTreeMatcher {

  private static final Matcher<ExpressionTree> IMMUTABLE_FACTORY =
      staticMethod()
          .onClass("java.util.Collections")
          .namedAnyOf(
              "emptyList",
              "emptyMap",
              "emptyNavigableMap",
              "emptyNavigableSet",
              "emptySet",
              "emptySortedMap",
              "emptySortedSet",
              "singleton",
              "singletonList",
              "singletonMap");

  private static final Matcher<ExpressionTree> EMPTY_INITIALIZER =
      anyOf(
          constructor().forClass("java.util.ArrayList").withNoParameters(),
          constructor().forClass("java.util.HashMap").withNoParameters(),
          constructor().forClass("java.util.HashSet").withNoParameters(),
          constructor().forClass("java.util.LinkedHashMap").withNoParameters(),
          constructor().forClass("java.util.LinkedHashSet").withNoParameters(),
          constructor().forClass("java.util.LinkedList").withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.Lists")
              .namedAnyOf("newArrayList", "newLinkedList")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.Maps")
              .namedAnyOf("newHashMap", "newLinkedHashMap")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.Sets")
              .namedAnyOf("newHashSet", "newLinkedHashSet")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.HashBiMap")
              .named("create")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.HashBasedTable")
              .named("create")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.ArrayListMultimap")
              .named("create")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.HashMultimap")
              .named("create")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.LinkedHashMultimap")
              .named("create")
              .withNoParameters(),
          staticMethod()
              .onClass("com.google.common.collect.LinkedListMultimap")
              .named("create")
              .withNoParameters());

  private static final Matcher<ExpressionTree> IMMUTABLE =
      anyOf(
          IMMUTABLE_FACTORY,
          staticMethod().onClass("java.util.List").namedAnyOf("of", "copyOf"),
          staticMethod().onClass("java.util.Set").namedAnyOf("of", "copyOf"),
          staticMethod().onClass("java.util.Map").namedAnyOf("of", "ofEntries", "copyOf"),
          instanceMethod()
              .onDescendantOf("java.util.stream.Stream")
              .named("toList")
              .withNoParameters(),
          isSubtypeOf("com.google.common.collect.ImmutableCollection"),
          isSubtypeOf("com.google.common.collect.ImmutableMap"),
          isSubtypeOf("com.google.common.collect.ImmutableMultimap"),
          isSubtypeOf("com.google.common.collect.ImmutableTable"));

  private static final Matcher<ExpressionTree> MUTABLE =
      anyOf(
          isSubtypeOf("java.util.ArrayList"),
          isSubtypeOf("java.util.EnumMap"),
          isSubtypeOf("java.util.EnumSet"),
          isSubtypeOf("java.util.HashMap"),
          isSubtypeOf("java.util.HashSet"),
          isSubtypeOf("java.util.LinkedHashMap"),
          isSubtypeOf("java.util.LinkedHashSet"),
          isSubtypeOf("java.util.LinkedList"),
          isSubtypeOf("java.util.TreeMap"),
          isSubtypeOf("java.util.TreeSet"),
          isSubtypeOf("java.util.concurrent.ConcurrentHashMap"),
          isSubtypeOf("com.google.common.collect.EnumBiMap"),
          isSubtypeOf("com.google.common.collect.EnumHashBiMap"),
          isSubtypeOf("com.google.common.collect.HashBiMap"),
          isSubtypeOf("com.google.common.collect.ArrayListMultimap"),
          isSubtypeOf("com.google.common.collect.HashMultimap"),
          isSubtypeOf("com.google.common.collect.LinkedHashMultimap"),
          isSubtypeOf("com.google.common.collect.LinkedListMultimap"),
          isSubtypeOf("com.google.common.collect.TreeMultimap"),
          isSubtypeOf("com.google.common.collect.HashMultiset"),
          isSubtypeOf("com.google.common.collect.LinkedHashMultiset"),
          isSubtypeOf("com.google.common.collect.TreeMultiset"),
          isSubtypeOf("com.google.common.collect.EnumMultiset"),
          isSubtypeOf("com.google.common.collect.HashBasedTable"),
          isSubtypeOf("com.google.common.collect.TreeBasedTable"),
          instanceMethod()
              .onDescendantOf("com.google.common.collect.MultimapBuilder")
              .named("build"),
          staticMethod()
              .onClass("com.google.common.collect.Multimaps")
              .namedAnyOf(
                  "newMultimap", "newListMultimap", "newSetMultimap", "newSortedSetMultimap"));

  private static final Matcher<Tree> RETURNS_COLLECTION =
      anyOf(
          isSubtypeOf("java.util.Collection"),
          isSubtypeOf("java.util.Map"),
          isSubtypeOf("com.google.common.collect.Multimap"),
          isSubtypeOf("com.google.common.collect.Table"));

  private static final ImmutableMap<Matcher<Tree>, TypeDetails> REFACTORING_DETAILS =
      ImmutableMap.<Matcher<Tree>, TypeDetails>builder()
          .put(
              isSubtypeOf("com.google.common.collect.BiMap"),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableBiMap",
                  instanceMethod()
                      .onDescendantOf("com.google.common.collect.BiMap")
                      .namedAnyOf("put", "putAll"),
                  nothing()))
          .put(
              isSubtypeOf("java.util.SortedMap"),
              TypeDetails.copyOnly("com.google.common.collect.ImmutableSortedMap", "copyOfSorted"))
          .put(
              allOf(
                  isSubtypeOf("java.util.Map"),
                  not(isSubtypeOf("com.google.common.collect.BiMap")),
                  not(isSubtypeOf("java.util.SortedMap"))),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableMap",
                  instanceMethod().onDescendantOf("java.util.Map").namedAnyOf("put", "putAll"),
                  isSubtypeOf("java.util.SortedMap")))
          .put(
              isSubtypeOf("java.util.List"),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableList",
                  instanceMethod().onDescendantOf("java.util.List").namedAnyOf("add", "addAll"),
                  nothing()))
          .put(
              isSubtypeOf("java.util.SortedSet"),
              TypeDetails.copyOnly("com.google.common.collect.ImmutableSortedSet", "copyOfSorted"))
          .put(
              allOf(isSubtypeOf("java.util.Set"), not(isSubtypeOf("java.util.SortedSet"))),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableSet",
                  instanceMethod().onDescendantOf("java.util.Set").namedAnyOf("add", "addAll"),
                  isSubtypeOf("java.util.SortedSet")))
          .put(
              isSubtypeOf("com.google.common.collect.SortedMultiset"),
              TypeDetails.copyOnly(
                  "com.google.common.collect.ImmutableSortedMultiset", "copyOfSorted"))
          .put(
              allOf(
                  isSubtypeOf("com.google.common.collect.Multiset"),
                  not(isSubtypeOf("com.google.common.collect.SortedMultiset"))),
              TypeDetails.copyOnly("com.google.common.collect.ImmutableMultiset", "copyOf"))
          .put(
              isSubtypeOf("com.google.common.collect.ListMultimap"),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableListMultimap",
                  instanceMethod()
                      .onDescendantOf("com.google.common.collect.ListMultimap")
                      .namedAnyOf("put", "putAll"),
                  nothing()))
          .put(
              isSubtypeOf("com.google.common.collect.SetMultimap"),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableSetMultimap",
                  instanceMethod()
                      .onDescendantOf("com.google.common.collect.SetMultimap")
                      .namedAnyOf("put", "putAll"),
                  isSubtypeOf("com.google.common.collect.SortedSetMultimap")))
          .put(
              allOf(
                  isSubtypeOf("com.google.common.collect.Multimap"),
                  not(isSubtypeOf("com.google.common.collect.ListMultimap")),
                  not(isSubtypeOf("com.google.common.collect.SetMultimap"))),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableMultimap",
                  instanceMethod()
                      .onDescendantOf("com.google.common.collect.Multimap")
                      .namedAnyOf("put", "putAll"),
                  isSubtypeOf("com.google.common.collect.SetMultimap")))
          .put(
              isSubtypeOf("com.google.common.collect.Table"),
              TypeDetails.of(
                  "com.google.common.collect.ImmutableTable",
                  instanceMethod()
                      .onDescendantOf("com.google.common.collect.Table")
                      .namedAnyOf("put", "putAll"),
                  isSubtypeOf("com.google.common.collect.TreeBasedTable")))
          .buildOrThrow();

  @Override
  public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
    VariableMutabilityScanner variableMutabilityScanner = new VariableMutabilityScanner(state);
    variableMutabilityScanner.scan(state.getPath(), null);
    new ReturnTypesScanner(
            state, variableMutabilityScanner.immutable, variableMutabilityScanner.mutable)
        .scan(state.getPath(), null);
    return Description.NO_MATCH;
  }

  private static final class VariableMutabilityScanner extends TreePathScanner<Void, Void> {
    private final VisitorState state;

    private final Set<VarSymbol> mutable = new HashSet<>();
    private final Set<VarSymbol> immutable = new HashSet<>();

    private VariableMutabilityScanner(VisitorState state) {
      this.state = state;
    }

    @Override
    public Void visitVariable(VariableTree variableTree, Void unused) {
      VarSymbol symbol = getSymbol(variableTree);
      ExpressionTree initializer = variableTree.getInitializer();
      if (initializer != null
          && getType(initializer) != null
          && getType(initializer).getKind() != TypeKind.NULL
          && RETURNS_COLLECTION.matches(initializer, state)) {
        if (IMMUTABLE.matches(initializer, state)) {
          immutable.add(symbol);
        }
        if (MUTABLE.matches(initializer, state)) {
          mutable.add(symbol);
        }
      }
      return super.visitVariable(variableTree, null);
    }
  }

  private final class ReturnTypesScanner extends SuppressibleTreePathScanner<Void, Void> {
    private final Set<VarSymbol> mutable;
    private final Set<VarSymbol> immutable;

    private ReturnTypesScanner(
        VisitorState state, Set<VarSymbol> immutable, Set<VarSymbol> mutable) {
      super(state);
      this.immutable = immutable;
      this.mutable = mutable;
    }

    @Override
    public Void visitMethod(MethodTree methodTree, Void unused) {
      if (!RETURNS_COLLECTION.matches(methodTree.getReturnType(), state)) {
        return super.visitMethod(methodTree, null);
      }
      MethodScanner scanner = new MethodScanner();
      scanner.scan(getCurrentPath(), null);
      if (!scanner.immutableReturns.isEmpty() && !scanner.mutableReturns.isEmpty()) {
        state.reportMatch(
            buildDescription(methodTree)
                .addAllFixes(
                    generateFixes(
                        ImmutableList.<ReturnTree>builder()
                            .addAll(scanner.mutableReturns)
                            .addAll(scanner.immutableReturns)
                            .build(),
                        getCurrentPath(),
                        state))
                .build());
      }
      return super.visitMethod(methodTree, null);
    }

    private final class MethodScanner extends TreePathScanner<Void, Void> {
      private final List<ReturnTree> immutableReturns = new ArrayList<>();
      private final List<ReturnTree> mutableReturns = new ArrayList<>();
      private boolean skipMethods = false;

      @Override
      public Void visitMethod(MethodTree node, Void unused) {
        if (skipMethods) {
          return null;
        }
        skipMethods = true;
        return super.visitMethod(node, null);
      }

      @Override
      public Void visitReturn(ReturnTree returnTree, Void unused) {
        if (returnTree.getExpression() instanceof IdentifierTree) {
          Symbol symbol = getSymbol(returnTree.getExpression());
          if (mutable.contains(symbol)) {
            mutableReturns.add(returnTree);
            return super.visitReturn(returnTree, null);
          }
          if (immutable.contains(symbol)) {
            immutableReturns.add(returnTree);
            return super.visitReturn(returnTree, null);
          }
        }
        Type type = getType(returnTree.getExpression());
        if (type == null || type.getKind() == TypeKind.NULL) {
          return super.visitReturn(returnTree, null);
        }
        if (IMMUTABLE.matches(returnTree.getExpression(), state)) {
          immutableReturns.add(returnTree);
        }
        if (MUTABLE.matches(returnTree.getExpression(), state)) {
          mutableReturns.add(returnTree);
        }
        return super.visitReturn(returnTree, null);
      }

      @Override
      public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
        return null;
      }
    }
  }

  private static ImmutableList<SuggestedFix> generateFixes(
      List<ReturnTree> returnTrees, TreePath methodTree, VisitorState state) {
    SuggestedFix.Builder simpleFix = SuggestedFix.builder();
    SuggestedFix.Builder fixWithBuilders = SuggestedFix.builder();
    boolean anyBuilderFixes = false;

    Matcher<Tree> returnTypeMatcher = null;
    for (Map.Entry<Matcher<Tree>, TypeDetails> entry : REFACTORING_DETAILS.entrySet()) {
      Tree returnType = ((MethodTree) methodTree.getLeaf()).getReturnType();
      Matcher<Tree> matcher = entry.getKey();
      if (matcher.matches(returnType, state)) {
        // Only change the return type if the method is not overridable, otherwise this could
        // break builds.
        if (!methodCanBeOverridden(getSymbol((MethodTree) methodTree.getLeaf()))) {
          SuggestedFix.Builder fixBuilder = SuggestedFix.builder();
          fixBuilder.replace(
              ASTHelpers.getErasedTypeTree(returnType),
              qualifyType(state, fixBuilder, entry.getValue().immutableType()));
          simpleFix.merge(fixBuilder);
          fixWithBuilders.merge(fixBuilder);
        }
        returnTypeMatcher = isSubtypeOf(entry.getValue().immutableType());
        break;
      }
    }
    if (returnTypeMatcher == null) {
      return ImmutableList.of();
    }
    for (ReturnTree returnTree : returnTrees) {
      if (returnTypeMatcher.matches(returnTree.getExpression(), state)) {
        continue;
      }
      for (Map.Entry<Matcher<Tree>, TypeDetails> entry : REFACTORING_DETAILS.entrySet()) {
        Matcher<Tree> predicate = entry.getKey();
        TypeDetails typeDetails = entry.getValue();
        ExpressionTree expression = returnTree.getExpression();
        // Skip already immutable returns.
        if (!predicate.matches(expression, state)) {
          continue;
        }
        if (expression instanceof IdentifierTree) {
          SuggestedFix simple = applySimpleFix(typeDetails, expression, state);
          // If we're returning an identifier of this mutable type, try to turn it into a Builder.
          ReturnTypeFixer returnTypeFixer =
              new ReturnTypeFixer(getSymbol(expression), typeDetails, state);
          returnTypeFixer.scan(methodTree, null);

          anyBuilderFixes |= !returnTypeFixer.failed;
          simpleFix.merge(simple);
          fixWithBuilders.merge(returnTypeFixer.failed ? simple : returnTypeFixer.fix.build());
          break;
        }
        if (IMMUTABLE_FACTORY.matches(expression, state)) {
          SuggestedFix.Builder fix = SuggestedFix.builder();
          fix.replace(
              ((MethodInvocationTree) expression).getMethodSelect(),
              qualifyType(state, fix, typeDetails.immutableType()) + ".of");
          simpleFix.merge(fix);
          fixWithBuilders.merge(fix);
          break;
        }

        SuggestedFix simple = applySimpleFix(typeDetails, expression, state);
        simpleFix.merge(simple);
        fixWithBuilders.merge(simple);
        break;
      }
    }
    if (!anyBuilderFixes) {
      return ImmutableList.of(simpleFix.build());
    }
    return ImmutableList.of(
        simpleFix.build(),
        fixWithBuilders
            .setShortDescription(
                "Fix using builders. Warning: this may change behaviour "
                    + "if duplicate keys are added to ImmutableMap.Builder.")
            .build());
  }

  private static SuggestedFix applySimpleFix(
      TypeDetails typeDetails, ExpressionTree expression, VisitorState state) {
    SuggestedFix.Builder fix = SuggestedFix.builder();
    fix.replace(
        expression,
        String.format(
            "%s.%s(%s)",
            qualifyType(state, fix, typeDetails.immutableType()),
            typeDetails.copyMethod(),
            state.getSourceForNode(expression)));
    return fix.build();
  }

  private static final class ReturnTypeFixer extends TreePathScanner<Void, Void> {
    private final Symbol symbol;
    private final TypeDetails details;
    private final VisitorState state;
    private final SuggestedFix.Builder fix = SuggestedFix.builder();
    private boolean builderifiedVariable = false;
    private boolean failed = false;

    private ReturnTypeFixer(Symbol symbol, TypeDetails details, VisitorState state) {
      this.symbol = symbol;
      this.details = details;
      this.state = state;
    }

    @Override
    public Void visitVariable(VariableTree variableTree, Void unused) {
      if (!getSymbol(variableTree).equals(symbol)) {
        return super.visitVariable(variableTree, null);
      }
      if (variableTree.getInitializer() == null
          || !EMPTY_INITIALIZER.matches(variableTree.getInitializer(), state)
          || details.skipTypes().matches(variableTree.getInitializer(), state)) {
        failed = true;
        return null;
      }

      Tree erasedType = ASTHelpers.getErasedTypeTree(variableTree.getType());
      // don't try to replace synthetic nodes for `var`
      if (!hasImplicitType(variableTree, state)) {
        fix.replace(erasedType, qualifyType(state, fix, details.builderType()));
      }
      if (variableTree.getInitializer() != null) {
        fix.replace(
            variableTree.getInitializer(),
            qualifyType(state, fix, details.immutableType()) + ".builder()");
      }
      builderifiedVariable = true;
      return super.visitVariable(variableTree, null);
    }

    @Override
    public Void visitIdentifier(IdentifierTree identifier, Void unused) {
      Tree parent = getCurrentPath().getParentPath().getLeaf();
      if (!getSymbol(identifier).equals(symbol)) {
        return null;
      }
      if (parent instanceof VariableTree variable) {
        fix.replace(variable.getType(), qualifyType(state, fix, details.builderType()));
        return null;
      }
      if (parent instanceof MemberSelectTree) {
        Tree grandParent = getCurrentPath().getParentPath().getParentPath().getLeaf();
        if (grandParent instanceof MethodInvocationTree methodInvocationTree) {
          if (!details.appendMethods().matches(methodInvocationTree, state)) {
            failed = true;
            return null;
          }
        }
        return null;
      }
      if (!builderifiedVariable) {
        failed = true;
        return null;
      }
      if (parent instanceof ReturnTree) {
        fix.postfixWith(identifier, ".build()");
      }
      return null;
    }
  }

  record TypeDetails(
      String immutableType,
      String builderType,
      String copyMethod,
      Matcher<ExpressionTree> appendMethods,
      Matcher<Tree> skipTypes) {
    static TypeDetails of(
        String immutableType, Matcher<ExpressionTree> appendMethods, Matcher<Tree> skipTypes) {
      return new TypeDetails(
          immutableType, immutableType + ".Builder", "copyOf", appendMethods, skipTypes);
    }

    static TypeDetails copyOnly(String immutableType, String copyMethod) {
      return new TypeDetails(
          immutableType, immutableType + ".Builder", copyMethod, nothing(), anything());
    }
  }
}
