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

import static com.google.errorprone.refaster.Unifier.unifications;

import com.google.auto.value.AutoValue;
import com.google.common.collect.ImmutableMap;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.TreeVisitor;
import com.sun.tools.javac.tree.JCTree.JCConditional;
import org.jspecify.annotations.Nullable;

/// [UTree] version of [ConditionalExpressionTree].
///
/// @author lowasser@google.com (Louis Wasserman)
@AutoValue
abstract class UConditional extends UExpression implements ConditionalExpressionTree {
  private static final long serialVersionUID = 0;

  public static UConditional create(
      UExpression conditionExpr, UExpression trueExpr, UExpression falseExpr) {
    return new AutoValue_UConditional(conditionExpr, trueExpr, falseExpr);
  }

  @Override
  public abstract UExpression getCondition();

  @Override
  public abstract UExpression getTrueExpression();

  @Override
  public abstract UExpression getFalseExpression();

  @Override
  public @Nullable Choice<Unifier> visitConditionalExpression(
      ConditionalExpressionTree conditional, Unifier unifier) {
    return getCondition()
        .unify(conditional.getCondition(), unifier.fork())
        .flatMap(unifications(getTrueExpression(), conditional.getTrueExpression()))
        .flatMap(unifications(getFalseExpression(), conditional.getFalseExpression()))
        .concat(
            getCondition()
                .negate()
                .unify(conditional.getCondition(), unifier.fork())
                .flatMap(unifications(getFalseExpression(), conditional.getTrueExpression()))
                .flatMap(unifications(getTrueExpression(), conditional.getFalseExpression())));
  }

  @Override
  void collectRequirements(ImmutableMap<String, UType> argTypes, TemplateRequirements out) {
    collectRequirements(getCondition(), argTypes, out);
    collectRequirements(getTrueExpression(), argTypes, out);
    collectRequirements(getFalseExpression(), argTypes, out);
  }

  @Override
  RootDispatch classifyRootDispatch() {
    return RootDispatch.ofKind(Kind.CONDITIONAL_EXPRESSION);
  }

  @Override
  public Kind getKind() {
    return Kind.CONDITIONAL_EXPRESSION;
  }

  @Override
  public <R, D> R accept(TreeVisitor<R, D> visitor, D data) {
    return visitor.visitConditionalExpression(this, data);
  }

  @Override
  public JCConditional inline(Inliner inliner) throws CouldNotResolveImportException {
    return inliner
        .maker()
        .Conditional(
            getCondition().inline(inliner),
            getTrueExpression().inline(inliner),
            getFalseExpression().inline(inliner));
  }
}
