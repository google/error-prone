/*
 * Copyright 2025 The Error Prone Authors.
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

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.util.ASTHelpers.getStartPosition;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.MoreAnnotations.targetsElement;

import com.google.errorprone.BugPattern;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.CompilationUnitTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.SourceVersion;
import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TryTree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.TypeTag;
import java.lang.annotation.ElementType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.lang.model.element.ElementKind;

/// A bug pattern that suggests renaming unused variables to `var _`.
@BugPattern(
    summary = "Use the unnamed variable syntax (`_`) for unused variables and lambda parameters.",
    severity = WARNING)
public final class UnnamedVariable extends BugChecker implements CompilationUnitTreeMatcher {

  private final boolean onlyRenameVariablesNamedUnused;

  @Inject
  UnnamedVariable(ErrorProneFlags errorProneFlags) {
    this.onlyRenameVariablesNamedUnused =
        errorProneFlags.getBoolean("UnnamedVariable:OnlyRenameVariablesNamedUnused").orElse(true);
  }

  @Override
  public Description matchCompilationUnit(CompilationUnitTree tree, VisitorState state) {
    if (!SourceVersion.supportsUnnamedVariablesAndPatterns(state.context)) {
      return NO_MATCH;
    }
    // Temporarily disable this check for Android code, as some Android code doesn't yet support
    // the unnamed variable syntax.
    if (state.isAndroidCompatible()) {
      return NO_MATCH;
    }
    VariableFinder finder = new VariableFinder(state);
    finder.scan(tree, null);
    Set<Symbol> unusedSymbols = finder.unusedSymbols.keySet();
    finder.unusedSymbols.forEach((symbol, path) -> {
      VariableTree varTree = (VariableTree) path.getLeaf();
      state.reportMatch(
          describeMatch(varTree, buildFix(varTree, symbol, path, state, unusedSymbols)));
    });
    return NO_MATCH;
  }

  private static SuggestedFix buildFix(
      VariableTree tree,
      Symbol symbol,
      TreePath path,
      VisitorState state,
      Set<Symbol> unusedSymbols) {
    if (symbol.getKind() == ElementKind.PARAMETER
        && canRemoveLambdaParameterType(path, unusedSymbols)) {
      // TODO(kak): we should also drop unnecessary parens. E.g.,
      // before:  `(String unused) -> 1`
      // after:   `(_) -> 1`
      // ideally: `_ -> 1`
      return SuggestedFix.replace(tree, "_");
    }
    SuggestedFix fix = SuggestedFixes.renameVariable(tree, "_", state);
    if (canUseVar(tree, symbol, path)) {
      SuggestedFix.Builder builder = fix.toBuilder();
      SuggestedFixes.replaceVariableType(tree, "var", state)
          .ifPresent(typeFix -> {
            builder.merge(typeFix);
            for (AnnotationTree annotation : tree.getModifiers().getAnnotations()) {
              if (!targetsElement(getSymbol(annotation), ElementType.LOCAL_VARIABLE)) {
                builder.delete(annotation);
              }
            }
          });
      return builder.build();
    }
    return fix;
  }

  /// Returns true if we can remove the declared type of the lambda parameter at the given
  /// [TreePath].
  private static boolean canRemoveLambdaParameterType(TreePath path, Set<Symbol> unusedSymbols) {
    // We can only remove the declared type if variable is used as an initializer in a
    // `VariableTree` or as the expression in an `AssignmentTree`, as these are contexts in which
    // parameter types can be reliably inferred.
    TreePath parentPath = path.getParentPath();
    if (!(parentPath.getLeaf() instanceof LambdaExpressionTree lambda)
        || !switch (parentPath.getParentPath().getLeaf()) {
          case VariableTree varTree -> varTree.getInitializer() == lambda;
          case AssignmentTree assignmentTree -> assignmentTree.getExpression() == lambda;
          default -> false;
        }) {
      return false;
    }
    // Java does not allow mixing declared and inferred types for formal parameters in a lambda
    // expression, so we can only strip the parameter type if all parameters in the lambda without
    // an inferred type will be replaced with _.
    for (VariableTree param : lambda.getParameters()) {
      if (param.getType() != null && !unusedSymbols.contains(getSymbol(param))) {
        return false;
      }
    }
    return true;
  }

  /// Returns true if the given variable can be declared using `var`. This is true if the variable
  /// is:
  ///
  /// - A local or resource variable.
  /// - Part of an enhanced for loop or has an initializer whose type can be inferred for `var` (JLS
  ///   14.4.1).
  /// - Not part of a compound declaration (e.g., `int a, b;`).
  private static boolean canUseVar(VariableTree tree, Symbol symbol, TreePath path) {
    boolean isLocalOrResource =
        switch (symbol.getKind()) {
          case LOCAL_VARIABLE, RESOURCE_VARIABLE -> true;
          default -> false;
        };
    boolean isForEachOrHasInitializer =
        path.getParentPath().getLeaf() instanceof EnhancedForLoopTree
            || (tree.getInitializer() != null && hasValidVarInitializer(tree.getInitializer()));
    boolean isNotCompound = !isPartOfCompoundDeclaration(tree, path);

    return isLocalOrResource && isForEachOrHasInitializer && isNotCompound;
  }

  /// Returns true if it is safe to replace the variable's declared type with `var` given its
  /// initializer (JLS 14.4.1).
  ///
  /// Returns false if the initializer has the `null` type, or if scanning the initializer finds any
  /// of the following:
  ///
  /// - a lambda expression or method reference
  /// - an array initializer without an explicit element type (e.g., `{1, 2}`)
  /// - an anonymous class using the diamond operator (e.g., `new Comparator<>() {...}`, which would
  ///   infer `Comparator<Object>` without a target type and can break `@Override` methods)
  ///
  /// The scan stops descending at subexpressions that supply their own target types independently
  /// of the variable's declared type:
  ///
  /// - casts
  /// - array creations with an explicit element type (e.g., `new int[] {1, 2}`)
  /// - non-generic method invocations, or generic ones with explicit type arguments
  /// - class instance creations without the diamond operator (e.g., `new Thread(this::bar)`)
  ///
  /// For generic method invocations without explicit type arguments and non-anonymous diamond class
  /// instance creations, only the arguments are scanned, conservatively keeping the explicit type
  /// when an argument contains one of the constructs above (e.g., `List.of(() -> {})`).
  private static boolean hasValidVarInitializer(ExpressionTree initializer) {
    if (getType(initializer).hasTag(TypeTag.BOT)) {
      return false;
    }
    var scanner =
        new TreeScanner<Void, Void>() {
          boolean needsExplicitType = false;

          @Override
          public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
            // If the method is not generic or has explicit type arguments, we are OK.
            if (getSymbol(tree).getTypeParameters().isEmpty()
                || !tree.getTypeArguments().isEmpty()) {
              return null;
            }
            // Otherwise, we are only OK if the arguments don't have problematic constructs.
            return scan(tree.getArguments(), null);
          }

          @Override
          public Void visitLambdaExpression(LambdaExpressionTree tree, Void unused) {
            needsExplicitType = true;
            return null;
          }

          @Override
          public Void visitMemberReference(MemberReferenceTree tree, Void unused) {
            needsExplicitType = true;
            return null;
          }

          @Override
          public Void visitNewArray(NewArrayTree tree, Void unused) {
            if (tree.getType() == null) {
              needsExplicitType = true;
            }
            return null;
          }

          @Override
          public Void visitNewClass(NewClassTree tree, Void unused) {
            Tree identifier = tree.getIdentifier();
            if (identifier instanceof AnnotatedTypeTree annotatedType) {
              identifier = annotatedType.getUnderlyingType();
            }
            boolean isDiamond =
                identifier instanceof ParameterizedTypeTree parameterizedType
                    && parameterizedType.getTypeArguments().isEmpty();
            if (!isDiamond) {
              return null;
            }
            if (tree.getClassBody() != null) {
              needsExplicitType = true;
              return null;
            }
            return scan(tree.getArguments(), null);
          }

          // A cast provides a target type for any nested poly expressions.
          @Override
          public Void visitTypeCast(TypeCastTree tree, Void unused) {
            return null;
          }
        };
    scanner.scan(initializer, null);
    return !scanner.needsExplicitType;
  }

  /// Returns true if the given variable is part of a compound declaration (e.g., `int a, b;`). In
  /// javac, compound declarations share the same type tree object instance and start position.
  private static boolean isPartOfCompoundDeclaration(VariableTree tree, TreePath path) {
    Tree parent = path.getParentPath().getLeaf();
    if (parent instanceof BlockTree blockTree) {
      return isCompound(tree, blockTree.getStatements());
    }
    if (parent instanceof ForLoopTree forLoopTree) {
      return isCompound(tree, forLoopTree.getInitializer());
    }
    if (parent instanceof TryTree tryTree) {
      return isCompound(tree, tryTree.getResources());
    }
    return false;
  }

  /// Returns true if any other variable in the list of trees shares the same start position as the
  /// given variable.
  private static boolean isCompound(VariableTree tree, List<? extends Tree> trees) {
    for (Tree sibling : trees) {
      if (sibling instanceof VariableTree siblingVar && siblingVar != tree) {
        if (getStartPosition(sibling) == getStartPosition(tree)) {
          return true;
        }
      }
    }
    return false;
  }

  private final class VariableFinder extends TreePathScanner<Void, Void> {

    private final VisitorState state;

    private final Map<Symbol, TreePath> unusedSymbols = new HashMap<>();

    private VariableFinder(VisitorState state) {
      this.state = state;
    }

    @Override
    public Void visitVariable(VariableTree tree, Void unused) {
      handleVariable(tree);
      return super.visitVariable(tree, null);
    }

    @Override
    public Void visitIdentifier(IdentifierTree tree, Void unused) {
      Symbol symbol = getSymbol(tree);
      this.unusedSymbols.remove(symbol);
      return null;
    }

    private void handleVariable(VariableTree tree) {
      // This doesn't use SuppressibleTreePathScanner because we want to keep descending into
      // trees with suppressions to look for usages of the variables.
      if (isSuppressed(tree, state)) {
        return;
      }
      Symbol symbol = getSymbol(tree);
      if (symbol.getSimpleName().isEmpty()) {
        return;
      }
      // If a variable is named 'unused' and is actually unused, there's a strong readability
      // argument for using _. For more descriptive names, there may be some readability benefit
      // to keeping the name, and there's also a small change it's only accidentally unused and
      // renaming it would sweep an UnusedVariable finding under the rug.
      //
      // TODO: cushon - consider more heuristics, like single-parameter identifiers, where the
      // rename to _ is very likely to be an improvement.
      // TODO: cushon - consider looking for variables that start with unused
      if (onlyRenameVariablesNamedUnused && !symbol.getSimpleName().contentEquals("unused")) {
        return;
      }
      TreePath path = getCurrentPath();
      boolean allowedUnnamed =
          switch (symbol.getKind()) {
            case LOCAL_VARIABLE ->
                tree.getInitializer() != null
                    || getCurrentPath().getParentPath().getLeaf() instanceof EnhancedForLoopTree;
            case EXCEPTION_PARAMETER, RESOURCE_VARIABLE, BINDING_VARIABLE -> true;
            case PARAMETER ->
                getCurrentPath().getParentPath().getLeaf() instanceof LambdaExpressionTree;
            default -> false;
          };
      if (allowedUnnamed) {
        unusedSymbols.put(symbol, path);
      }
    }
  }
}
