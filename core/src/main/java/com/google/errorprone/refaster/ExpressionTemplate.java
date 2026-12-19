/*
 * Copyright 2013 The Error Prone Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.errorprone.refaster;

import static com.google.common.base.Preconditions.checkState;
import static java.util.logging.Level.FINE;
import static java.util.logging.Level.SEVERE;

import com.google.auto.value.AutoValue;
import com.google.common.base.Function;
import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.errorprone.fixes.Fix;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.refaster.annotation.AlsoNegation;
import com.google.errorprone.refaster.annotation.UseImportPolicy;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.TypeTag;
import com.sun.tools.javac.code.Types;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCArrayAccess;
import com.sun.tools.javac.tree.JCTree.JCAssign;
import com.sun.tools.javac.tree.JCTree.JCAssignOp;
import com.sun.tools.javac.tree.JCTree.JCBinary;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.tree.JCTree.JCConditional;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCFieldAccess;
import com.sun.tools.javac.tree.JCTree.JCInstanceOf;
import com.sun.tools.javac.tree.JCTree.JCMemberReference;
import com.sun.tools.javac.tree.JCTree.JCNewClass;
import com.sun.tools.javac.tree.JCTree.JCPrimitiveTypeTree;
import com.sun.tools.javac.tree.JCTree.JCTypeCast;
import com.sun.tools.javac.tree.JCTree.JCUnary;
import com.sun.tools.javac.tree.TreeInfo;
import com.sun.tools.javac.util.Context;
import com.sun.tools.javac.util.List;
import com.sun.tools.javac.util.Warner;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/// Implementation of a template to match and replace an expression anywhere in an AST.
///
/// @author lowasser@google.com (Louis Wasserman)
@AutoValue
public abstract class ExpressionTemplate extends Template<ExpressionTemplateMatch>
    implements Unifiable<JCExpression> {
  private static final long serialVersionUID = 0;

  private static final Logger logger = Logger.getLogger(ExpressionTemplate.class.toString());

  public static ExpressionTemplate create(UExpression expression, UType returnType) {
    return create(ImmutableMap.<String, UType>of(), expression, returnType);
  }

  public static ExpressionTemplate create(
      Map<String, ? extends UType> expressionArgumentTypes,
      UExpression expression,
      UType returnType) {
    return create(
        ImmutableClassToInstanceMap.of(),
        ImmutableList.<UTypeVar>of(),
        expressionArgumentTypes,
        expression,
        returnType);
  }

  public static ExpressionTemplate create(
      ImmutableClassToInstanceMap<Annotation> annotations,
      Iterable<UTypeVar> typeVariables,
      Map<String, ? extends UType> expressionArgumentTypes,
      UExpression expression,
      UType returnType) {
    return new AutoValue_ExpressionTemplate(
        annotations,
        ImmutableList.of(),
        ImmutableList.copyOf(typeVariables),
        ImmutableMap.copyOf(expressionArgumentTypes),
        expression,
        returnType);
  }

  @Override
  public ExpressionTemplate withRuleTypeVariables(Iterable<UTypeVar> ruleTypeVariables) {
    return new AutoValue_ExpressionTemplate(
        annotations(),
        ImmutableList.copyOf(ruleTypeVariables),
        templateTypeVariables(),
        expressionArgumentTypes(),
        expression(),
        returnType());
  }

  abstract UExpression expression();

  abstract UType returnType();

  public boolean generateNegation() {
    return annotations().containsKey(AlsoNegation.class);
  }

  public ExpressionTemplate negation() {
    checkState(
        returnType().equals(UPrimitiveType.BOOLEAN),
        "Return type must be boolean to generate negation, but was %s",
        returnType());
    return new AutoValue_ExpressionTemplate(
        annotations(),
        ruleTypeVariables(),
        templateTypeVariables(),
        expressionArgumentTypes(),
        expression().negate(),
        returnType());
  }

  /// Returns the matches of this template against the specified target AST.
  @Override
  public Iterable<ExpressionTemplateMatch> match(
      JCTree target, Context context, JCCompilationUnit compilationUnit) {
    if (target instanceof JCExpression targetExpr) {
      Optional<Unifier> unifier =
          unify(
                  targetExpr,
                  new Unifier(context, compilationUnit, expressionArgumentTypes(), autoboxing()))
              .findFirst();
      if (unifier.isPresent()) {
        return ImmutableList.of(new ExpressionTemplateMatch(targetExpr, unifier.get()));
      }
    }
    return ImmutableList.of();
  }

  @Override
  Iterable<ExpressionTemplateMatch> match(
      JCTree target, Unifier.MatchContext matchContext, @Nullable TreePath currentPath) {
    if (target instanceof JCExpression targetExpr) {
      Optional<Unifier> unifier =
          unify(
                  targetExpr,
                  new Unifier(matchContext, currentPath, expressionArgumentTypes(), autoboxing()))
              .findFirst();
      if (unifier.isPresent()) {
        return ImmutableList.of(new ExpressionTemplateMatch(targetExpr, unifier.get()));
      }
    }
    return ImmutableList.of();
  }

  static boolean trueOrNull(@Nullable Boolean b) {
    return b == null || b;
  }

  /// Placeholders' verification step only checks that they use variables that haven't *yet* been
  /// matched to another local variable. This scanner reruns the verification step for the whole
  /// tree, returning false if a violation was found, and true or null otherwise.
  static final TreeScanner<Boolean, Unifier> PLACEHOLDER_VERIFIER =
      new TreeScanner<Boolean, Unifier>() {
        @Override
        public Boolean reduce(Boolean a, Boolean b) {
          return trueOrNull(a) && trueOrNull(b);
        }

        @Override
        public Boolean visitOther(Tree t, Unifier u) {
          if (t instanceof UPlaceholderExpression uPlaceholderExpression) {
            return uPlaceholderExpression.reverify(u);
          } else if (t instanceof UPlaceholderStatement uPlaceholderStatement) {
            return uPlaceholderStatement.reverify(u);
          } else {
            return super.visitOther(t, u);
          }
        }
      };

  @Override
  public Choice<Unifier> unify(JCExpression target, Unifier unifier) {
    return expression()
        .unify(target, unifier)
        .filter(u -> trueOrNull(PLACEHOLDER_VERIFIER.scan(expression(), u)))
        .mapIfPresent(
            new Function<Unifier, Optional<Unifier>>() {

              @Override
              public Optional<Unifier> apply(Unifier unifier) {
                Inliner inliner = unifier.createInliner();
                try {
                  List<Type> expectedTypes = expectedTypes(inliner);
                  List<Type> actualTypes = actualTypes(inliner);
                  /*
                   * TODO(cushon): the following is not true in javac8, which can apply target-typing to
                   * nested method invocations.
                   *
                   * The Java compiler's type inference doesn't directly take into account the expected
                   * return type, so we test the return type by treating the expected return type as an
                   * extra method argument, and the actual type of the return expression as its actual
                   * value.
                   */
                  if (target.type.getTag() != TypeTag.VOID) {
                    expectedTypes = expectedTypes.prepend(returnType().inline(inliner));
                    Type ty = target.type;
                    // Java 8 types conditional expressions by taking the *widest* possible type
                    // they could be allowed, instead of the narrowest, where Refaster really wants
                    // the narrowest type possible.  We reconstruct that by taking the lub of the
                    // types from each branch.
                    if (target instanceof ConditionalExpressionTree) {
                      JCConditional cond = (JCConditional) target;
                      Type trueTy = cond.truepart.type;
                      Type falseTy = cond.falsepart.type;
                      if (trueTy.getTag() == TypeTag.BOT) {
                        ty = falseTy;
                      } else if (falseTy.getTag() == TypeTag.BOT) {
                        ty = trueTy;
                      } else {
                        ty = Types.instance(unifier.getContext()).lub(trueTy, falseTy);
                      }
                    }
                    actualTypes = actualTypes.prepend(ty);
                  }
                  return typecheck(
                      unifier, inliner, new Warner(target), expectedTypes, actualTypes);
                } catch (CouldNotResolveImportException e) {
                  logger.log(FINE, "Failure to resolve import", e);
                  return Optional.empty();
                }
              }
            });
  }

  /// Generates a [SuggestedFix] replacing the specified match (usually of another template) with
  /// this template.
  @Override
  public Fix replace(ExpressionTemplateMatch match) {
    Inliner inliner = match.createInliner();
    if (annotations().containsKey(UseImportPolicy.class)) {
      inliner.setImportPolicy(annotations().getInstance(UseImportPolicy.class).value());
    }
    JCTree leaf = match.getLocation();
    JCTree parent =
        (JCTree)
            JavacTrees.instance(inliner.getContext())
                .getPath(inliner.compilationUnit(), leaf)
                .getParentPath()
                .getLeaf();
    int prec = getPrecedence(leaf, parent);
    SuggestedFix.Builder fix = SuggestedFix.builder();
    try {
      StringWriter writer = new StringWriter();
      pretty(inliner, writer).printExpr(expression().inline(inliner), prec);
      String replacement = writer.toString();
      if (parentNeedsParensForSign(leaf, parent, replacement, inliner)) {
        replacement = "(" + replacement + ")";
      }
      fix.replace(leaf, replacement);
    } catch (CouldNotResolveImportException e) {
      logger.log(SEVERE, "Failure to resolve in replacement", e);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return addImports(inliner, fix);
  }

  /// Returns the precedence level appropriate for unambiguously printing leaf as a subexpression of
  /// its parent.
  private static int getPrecedence(JCTree leaf, JCTree parent) {
    // In general, this should match the logic in com.sun.tools.javac.tree.Pretty.
    //
    // TODO(mdempsky): There are probably cases where we could omit parentheses
    // by tweaking the returned precedence, but they need careful review.
    // For example, consider a template to replace "add(a, b)" with "a + b",
    // which applied to "x + add(y, z)" would result in "x + (y + z)".
    // In most cases, we'd likely prefer "x + y + z" instead, but those aren't
    // always equivalent: "0L + (Integer.MIN_VALUE + Integer.MIN_VALUE)" yields
    // a different value than "0L + Integer.MIN_VALUE + Integer.MIN_VALUE" due
    // to integer promotion rules.

    return switch (parent) {
      case JCConditional conditional -> {
        // This intentionally differs from Pretty, because Pretty appears buggy:
        // https://mail.openjdk.java.net/pipermail/compiler-dev/2013-September/007303.html
        yield TreeInfo.condPrec + ((conditional.cond == leaf) ? 1 : 0);
      }
      case JCAssign assign -> TreeInfo.assignPrec + ((assign.lhs == leaf) ? 1 : 0);
      case JCAssignOp assignOp -> TreeInfo.assignopPrec + ((assignOp.lhs == leaf) ? 1 : 0);
      case JCUnary unused -> TreeInfo.opPrec(parent.getTag());
      case JCBinary binary -> TreeInfo.opPrec(parent.getTag()) + ((binary.rhs == leaf) ? 1 : 0);
      case JCTypeCast typeCast -> (typeCast.expr == leaf) ? TreeInfo.prefixPrec : TreeInfo.noPrec;
      case JCInstanceOf instanceOf -> TreeInfo.ordPrec + ((instanceOf.getType() == leaf) ? 1 : 0);
      case JCArrayAccess arrayAccess ->
          (arrayAccess.indexed == leaf) ? TreeInfo.postfixPrec : TreeInfo.noPrec;
      case JCFieldAccess fieldAccess ->
          (fieldAccess.selected == leaf) ? TreeInfo.postfixPrec : TreeInfo.noPrec;
      case JCMemberReference memberRef ->
          (memberRef.expr == leaf) ? TreeInfo.postfixPrec : TreeInfo.noPrec;
      case JCNewClass newClass -> (newClass.encl == leaf) ? TreeInfo.postfixPrec : TreeInfo.noPrec;
      default -> TreeInfo.noPrec;
    };
  }

  private static boolean parentNeedsParensForSign(
      JCTree leaf, JCTree parent, String replacement, Inliner inliner) throws IOException {
    return switch (parent) {
      case JCTypeCast typeCast ->
          typeCast.expr == leaf
              && !(typeCast.clazz instanceof JCPrimitiveTypeTree)
              && (replacement.startsWith("-") || replacement.startsWith("+"));
      case JCUnary unary ->
          unary.arg == leaf
              && ((unary.getTag() == JCTree.Tag.NEG && replacement.startsWith("-"))
                  || (unary.getTag() == JCTree.Tag.POS && replacement.startsWith("+")));
      case JCBinary binary ->
          binary.rhs == leaf
              && ((binary.getTag() == JCTree.Tag.MINUS
                      && replacement.startsWith("-")
                      && isImmediatelyPrecededBy(leaf, '-', inliner))
                  || (binary.getTag() == JCTree.Tag.PLUS
                      && replacement.startsWith("+")
                      && isImmediatelyPrecededBy(leaf, '+', inliner)));
      default -> false;
    };
  }

  private static boolean isImmediatelyPrecededBy(JCTree leaf, char ch, Inliner inliner)
      throws IOException {
    int startPos = leaf.getStartPosition();
    if (startPos <= 0) {
      return false;
    }
    CharSequence source = inliner.compilationUnit().getSourceFile().getCharContent(false);
    return startPos <= source.length() && source.charAt(startPos - 1) == ch;
  }
}
