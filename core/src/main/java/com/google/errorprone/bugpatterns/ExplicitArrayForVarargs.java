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

import static com.google.common.collect.Iterables.getOnlyElement;
import static com.google.common.collect.Streams.stream;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.util.ASTHelpers.constValue;
import static com.google.errorprone.util.ASTHelpers.getStartPosition;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.stripParentheses;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.NewClassTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Type.ArrayType;
import com.sun.tools.javac.code.Type.TypeVar;
import com.sun.tools.javac.tree.JCTree.JCMethodInvocation;
import com.sun.tools.javac.tree.JCTree.JCNewClass;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import javax.lang.model.type.TypeKind;

/// A [BugChecker]; see the summary.
@BugPattern(summary = "Avoid explicit array creation for varargs", severity = WARNING)
public final class ExplicitArrayForVarargs extends BugChecker
    implements MethodInvocationTreeMatcher, NewClassTreeMatcher {
  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    if (((JCMethodInvocation) tree).varargsElement != null) {
      return NO_MATCH;
    }
    return handle(tree, getSymbol(tree), tree.getArguments(), state);
  }

  @Override
  public Description matchNewClass(NewClassTree tree, VisitorState state) {
    if (((JCNewClass) tree).varargsElement != null) {
      return NO_MATCH;
    }
    return handle(tree, getSymbol(tree), tree.getArguments(), state);
  }

  private Description handle(
      Tree tree, MethodSymbol symbol, List<? extends ExpressionTree> args, VisitorState state) {
    if (!symbol.isVarArgs()) {
      return NO_MATCH;
    }
    if (args.isEmpty()) {
      return NO_MATCH;
    }
    // Bail out if we're calling an overload of the same method: it's likely we'll introduce
    // problems (delegating constructors are a common case).
    if (stream(state.getPath().getParentPath())
        .anyMatch(t ->
            getSymbol(t) instanceof MethodSymbol ms
                && ms.owner.equals(symbol.owner)
                && ms.name.contentEquals(symbol.name))) {
      return NO_MATCH;
    }
    // The last argument isn't substituting for varargs if it isn't in place of the varargs
    // parameter.
    if (args.size() != symbol.getParameters().size()) {
      return NO_MATCH;
    }
    if (!(args.getLast() instanceof NewArrayTree newArrayTree)) {
      return NO_MATCH;
    }
    var componentType = ((ArrayType) getType(newArrayTree)).getComponentType();
    // Bail out if we're constructing a multidimensional array (stripping the outer array would
    // leave invalid shorthand initializers like `{1, 2}, {3, 4}`).
    if (componentType instanceof ArrayType) {
      return NO_MATCH;
    }
    var initializers = newArrayTree.getInitializers();
    if (initializers == null) {
      var dimensions = newArrayTree.getDimensions();
      if (dimensions == null || dimensions.size() != 1) {
        return NO_MATCH;
      }
      if (!Objects.equals(constValue(getOnlyElement(dimensions), Integer.class), 0)) {
        return NO_MATCH;
      }
      return describeMatch(tree, SuggestedFixes.removeElement(newArrayTree, args, state));
    }
    if (initializers.size() == 1) {
      ExpressionTree onlyElement = getOnlyElement(initializers);
      Type elemType = state.getTypes().erasure(getType(onlyElement));
      if (elemType.getKind() == TypeKind.NULL || elemType instanceof ArrayType) {
        return NO_MATCH;
      }
      // Bail out if the sole element is (or may evaluate to) an unconstrained generic call (e.g.,
      // `Mockito.any()`), which after unwrapping could infer the varargs array type itself.
      if (anyResultExpression(onlyElement, ExplicitArrayForVarargs::isUnconstrainedGenericCall)) {
        return NO_MATCH;
      }
    }
    // Bail out if an initializer relies on assignment-context narrowing (e.g.,
    // `new byte[] {1, 2}` or `new Byte[] {1, 2}`), which is not allowed in method invocation
    // context.
    if (initializers.stream()
        .anyMatch(init -> !state.getTypes().isConvertible(getType(init), componentType))) {
      return NO_MATCH;
    }
    // Bail out if an initializer is (or may evaluate to) a lambda or method reference whose target
    // type comes from the explicit array rather than the varargs parameter.
    if (initializers.stream()
            .anyMatch(init ->
                anyResultExpression(
                    init,
                    e -> e instanceof LambdaExpressionTree || e instanceof MemberReferenceTree))
        && !state
            .getTypes()
            .isSameType(
                componentType,
                ((ArrayType) symbol.getParameters().getLast().type).getComponentType())) {
      return NO_MATCH;
    }
    var fix =
        initializers.isEmpty()
            ? SuggestedFixes.removeElement(newArrayTree, args, state)
            : SuggestedFix.builder()
                .replace(
                    getStartPosition(newArrayTree), getStartPosition(initializers.getFirst()), "")
                .replace(
                    state.getEndPosition(
                        newArrayTree.getInitializers().get(initializers.size() - 1)),
                    state.getEndPosition(newArrayTree),
                    "")
                .build();
    return describeMatch(tree, fix);
  }

  private static boolean isUnconstrainedGenericCall(ExpressionTree expr) {
    if (expr instanceof MethodInvocationTree mi && mi.getTypeArguments().isEmpty()) {
      MethodSymbol ms = getSymbol(mi);
      return ms.getReturnType() instanceof TypeVar tv && ms.getTypeParameters().contains(tv.tsym);
    }
    return false;
  }

  private static boolean anyResultExpression(
      ExpressionTree tree, Predicate<ExpressionTree> predicate) {
    ExpressionTree stripped = stripParentheses(tree);
    if (stripped instanceof ConditionalExpressionTree conditional) {
      return anyResultExpression(conditional.getTrueExpression(), predicate)
          || anyResultExpression(conditional.getFalseExpression(), predicate);
    }
    if (stripped instanceof SwitchExpressionTree switchExpr) {
      return switchExpr.getCases().stream()
          .anyMatch(caseTree ->
              caseTree.getBody() instanceof ExpressionTree bodyExpr
                  ? anyResultExpression(bodyExpr, predicate)
                  : Boolean.TRUE.equals(
                      new TreeScanner<Boolean, Void>() {
                        @Override
                        public Boolean reduce(Boolean r1, Boolean r2) {
                          return Boolean.TRUE.equals(r1) || Boolean.TRUE.equals(r2);
                        }

                        @Override
                        public Boolean visitYield(YieldTree yieldTree, Void unused) {
                          return anyResultExpression(yieldTree.getValue(), predicate);
                        }

                        @Override
                        public Boolean visitSwitchExpression(
                            SwitchExpressionTree nested, Void unused) {
                          return false;
                        }

                        @Override
                        public Boolean visitLambdaExpression(
                            LambdaExpressionTree lambda, Void unused) {
                          return false;
                        }

                        @Override
                        public Boolean visitClass(ClassTree classTree, Void unused) {
                          return false;
                        }
                      }.scan(caseTree, null)));
    }
    return predicate.test(stripped);
  }
}
