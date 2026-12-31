/*
 * Copyright 2026 The Error Prone Authors.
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
import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.util.ASTHelpers.containsComments;
import static com.google.errorprone.util.ASTHelpers.getReceiver;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.hasImplicitType;
import static com.google.errorprone.util.ASTHelpers.isSubtype;
import static com.google.errorprone.util.ASTHelpers.stripParentheses;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.LambdaExpressionTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.Tree.Kind;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.TypeTag;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A [BugChecker]; see the associated [BugPattern] annotation for details.
@BugPattern(
    summary = "This comparator can be written with Comparator.comparing() and thenComparing().",
    severity = SUGGESTION)
public final class ComparatorCombinators extends BugChecker implements LambdaExpressionTreeMatcher {
  private static final Matcher<ExpressionTree> COMPARE_TO =
      instanceMethod().onDescendantOf("java.lang.Comparable").named("compareTo");
  private static final Matcher<ExpressionTree> INTEGER_COMPARE =
      staticMethod().onClass("java.lang.Integer").named("compare");
  private static final Matcher<ExpressionTree> LONG_COMPARE =
      staticMethod().onClass("java.lang.Long").named("compare");
  private static final Matcher<ExpressionTree> DOUBLE_COMPARE =
      staticMethod().onClass("java.lang.Double").named("compare");

  /// A comparison of `key`, an expression on the first lambda parameter, with the same key of the
  /// second one. `suffix` selects the factory method, for example `Int` for `comparingInt`.
  private record Comparison(ExpressionTree key, String suffix) {}

  @Override
  public Description matchLambdaExpression(LambdaExpressionTree tree, VisitorState state) {
    Type comparator = getType(tree);
    if (comparator == null
        || !comparator.tsym.getQualifiedName().contentEquals("java.util.Comparator")) {
      return NO_MATCH;
    }
    ImmutableList<ExpressionTree> expressions = comparisonExpressions(tree);
    if (expressions.isEmpty() || containsComments(tree, state)) {
      return NO_MATCH;
    }
    VariableTree parameter = tree.getParameters().get(0);
    VarSymbol first = getSymbol(parameter);
    VarSymbol second = getSymbol(tree.getParameters().get(1));

    SuggestedFix.Builder fix = SuggestedFix.builder();
    StringBuilder replacement =
        new StringBuilder(SuggestedFixes.qualifyType(state, fix, "java.util.Comparator"));
    // Neither a call that is the receiver of another call nor one in a cast has a target type to
    // infer the type of an implicitly typed lambda parameter from.
    boolean explicitType =
        expressions.size() > 1
            || targetContext(state.getPath()) instanceof TypeCastTree
            || !hasImplicitType(parameter, state);
    String method = ".comparing";
    for (ExpressionTree expression : expressions) {
      Comparison comparison = parseComparison(expression, first, second, state);
      if (comparison == null) {
        return NO_MATCH;
      }
      String keyExtractor =
          keyExtractor(comparison.key(), parameter, first.type, explicitType, fix, state);
      if (keyExtractor == null) {
        return NO_MATCH;
      }
      replacement
          .append(method)
          .append(comparison.suffix())
          .append("(")
          .append(keyExtractor)
          .append(")");
      method = ".thenComparing";
      explicitType = false;
    }
    return describeMatch(tree, fix.replace(tree, replacement.toString()).build());
  }

  private static Tree targetContext(TreePath path) {
    do {
      path = path.getParentPath();
    } while (path.getLeaf() instanceof ParenthesizedTree);
    return path.getLeaf();
  }

  /// Returns the comparisons the lambda makes, in order, or an empty list if its body is neither a
  /// single expression nor of the form `int r = c1; if (r == 0) r = c2; if (r == 0) r = c3; return
  /// r;`.
  private static ImmutableList<ExpressionTree> comparisonExpressions(LambdaExpressionTree tree) {
    if (tree.getBody() instanceof ExpressionTree expression) {
      return ImmutableList.of(expression);
    }
    List<? extends StatementTree> statements = ((BlockTree) tree.getBody()).getStatements();
    if (statements.isEmpty()
        || !(statements.getLast() instanceof ReturnTree returnTree)
        || returnTree.getExpression() == null) {
      return ImmutableList.of();
    }
    if (statements.size() == 1) {
      return ImmutableList.of(returnTree.getExpression());
    }
    if (!(statements.getFirst() instanceof VariableTree result)
        || result.getInitializer() == null
        || !isReferenceTo(returnTree.getExpression(), getSymbol(result))) {
      return ImmutableList.of();
    }
    ImmutableList.Builder<ExpressionTree> expressions = ImmutableList.builder();
    expressions.add(result.getInitializer());
    for (StatementTree statement : statements.subList(1, statements.size() - 1)) {
      ExpressionTree next = assignedIfZero(statement, getSymbol(result));
      if (next == null) {
        return ImmutableList.of();
      }
      expressions.add(next);
    }
    return expressions.build();
  }

  /// Returns `e` if the statement is `if (result == 0) result = e;`.
  private static @Nullable ExpressionTree assignedIfZero(StatementTree tree, VarSymbol result) {
    if (!(tree instanceof IfTree ifTree)
        || ifTree.getElseStatement() != null
        || !(stripParentheses(ifTree.getCondition()) instanceof BinaryTree condition)
        || condition.getKind() != Kind.EQUAL_TO
        || !isReferenceTo(condition.getLeftOperand(), result)
        || !(stripParentheses(condition.getRightOperand()) instanceof LiteralTree literal)
        || !Integer.valueOf(0).equals(literal.getValue())) {
      return null;
    }
    StatementTree then = ifTree.getThenStatement();
    if (then instanceof BlockTree block && block.getStatements().size() == 1) {
      then = getOnlyElement(block.getStatements());
    }
    return then instanceof ExpressionStatementTree statement
            && statement.getExpression() instanceof AssignmentTree assignment
            && isReferenceTo(assignment.getVariable(), result)
        ? assignment.getExpression()
        : null;
  }

  private static @Nullable Comparison parseComparison(
      ExpressionTree tree, VarSymbol first, VarSymbol second, VisitorState state) {
    ExpressionTree left;
    ExpressionTree right;
    String suffix;
    switch (stripParentheses(tree)) {
      case BinaryTree minus when minus.getKind() == Kind.MINUS -> {
        left = minus.getLeftOperand();
        right = minus.getRightOperand();
        suffix = "Int";
        // A lambda that returns a long or a double does not compile, but char - char is an int.
        if (!state.getTypes().isSameType(getType(minus), state.getSymtab().intType)) {
          return null;
        }
      }
      case MethodInvocationTree call when COMPARE_TO.matches(call, state) -> {
        left = getReceiver(call);
        right = getOnlyElement(call.getArguments());
        suffix = "";
        if (left == null || !isComparableToItself(getType(left), state)) {
          return null;
        }
      }
      case MethodInvocationTree call when primitiveSuffix(call, state) != null -> {
        left = call.getArguments().get(0);
        right = call.getArguments().get(1);
        suffix = primitiveSuffix(call, state);
      }
      default -> {
        return null;
      }
    }
    left = stripParentheses(left);
    return !(left instanceof IdentifierTree) && isSameKey(left, right, first, second)
        ? new Comparison(left, suffix)
        : null;
  }

  private static @Nullable String primitiveSuffix(MethodInvocationTree tree, VisitorState state) {
    if (INTEGER_COMPARE.matches(tree, state)) {
      return "Int";
    }
    if (LONG_COMPARE.matches(tree, state)) {
      return "Long";
    }
    return DOUBLE_COMPARE.matches(tree, state) ? "Double" : null;
  }

  /// Whether the type satisfies the bound `U extends Comparable<? super U>` of `comparing`.
  private static boolean isComparableToItself(Type type, VisitorState state) {
    Type comparable = state.getTypes().asSuper(type, state.getSymtab().comparableType.tsym);
    return comparable != null
        && comparable.getTypeArguments().size() == 1
        && isSubtype(type, getOnlyElement(comparable.getTypeArguments()), state);
  }

  /// Whether both expressions are the same chain of fields and methods without arguments, `left` on
  /// the parameter `first` and `right` on `second`.
  private static boolean isSameKey(
      ExpressionTree left, ExpressionTree right, VarSymbol first, VarSymbol second) {
    left = stripParentheses(left);
    right = stripParentheses(right);
    if (left instanceof IdentifierTree) {
      return isReferenceTo(left, first) && isReferenceTo(right, second);
    }
    if (left instanceof MethodInvocationTree leftCall
        && right instanceof MethodInvocationTree rightCall) {
      return leftCall.getArguments().isEmpty()
          && rightCall.getArguments().isEmpty()
          && getSymbol(leftCall).getTypeParameters().isEmpty()
          && isSameKey(leftCall.getMethodSelect(), rightCall.getMethodSelect(), first, second);
    }
    return left instanceof MemberSelectTree leftSelect
        && right instanceof MemberSelectTree rightSelect
        && getSymbol(leftSelect).equals(getSymbol(rightSelect))
        && !getSymbol(leftSelect).isStatic()
        && isSameKey(leftSelect.getExpression(), rightSelect.getExpression(), first, second);
  }

  private static boolean isReferenceTo(ExpressionTree tree, VarSymbol variable) {
    return stripParentheses(tree) instanceof IdentifierTree identifier
        && variable.equals(getSymbol(identifier));
  }

  private static @Nullable String keyExtractor(
      ExpressionTree key,
      VariableTree parameter,
      Type type,
      boolean explicitType,
      SuggestedFix.Builder fix,
      VisitorState state) {
    if (key instanceof MethodInvocationTree call
        && getReceiver(call) instanceof IdentifierTree
        && type.hasTag(TypeTag.CLASS)
        && !type.tsym.isDirectlyOrIndirectlyLocal()
        && type.tsym.type.allparams().isEmpty()
        && !isOverloaded(getSymbol(call), type, state)) {
      return SuggestedFixes.qualifyType(state, fix, type) + "::" + getSymbol(call).getSimpleName();
    }
    String name = parameter.getName().toString();
    if (explicitType) {
      if (!type.hasTag(TypeTag.CLASS)
          || type.tsym.isDirectlyOrIndirectlyLocal()
          || type.isCompound()) {
        return null;
      }
      name = "(" + SuggestedFixes.qualifyType(state, fix, type) + " " + name + ")";
    }
    return name + " -> " + state.getSourceForNode(key);
  }

  /// Whether a reference to the method could also mean another one, which javac rejects or cannot
  /// use for inference. All overrides of the method itself have no parameters.
  private static boolean isOverloaded(MethodSymbol method, Type type, VisitorState state) {
    for (Symbol member :
        state.getTypes().membersClosure(type, false).getSymbolsByName(method.name)) {
      if (member instanceof MethodSymbol other && !other.getParameters().isEmpty()) {
        return true;
      }
    }
    return false;
  }
}
