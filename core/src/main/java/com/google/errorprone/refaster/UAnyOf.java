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

import com.google.auto.value.AutoValue;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TreeVisitor;
import com.sun.tools.javac.tree.JCTree.JCExpression;

/// `UExpression` allowing a match against any of a list of expressions.
///
/// @author lowasser@google.com (Louis Wasserman)
@AutoValue
public abstract class UAnyOf extends UExpression {
  private static final long serialVersionUID = 0;

  public static UAnyOf create(UExpression... expressions) {
    return create(ImmutableList.copyOf(expressions));
  }

  public static UAnyOf create(Iterable<? extends UExpression> expressions) {
    return new AutoValue_UAnyOf(ImmutableList.copyOf(expressions));
  }

  abstract ImmutableList<UExpression> expressions();

  @Override
  public UExpression negate() {
    ImmutableList.Builder<UExpression> negations = ImmutableList.builder();
    for (UExpression expression : expressions()) {
      negations.add(expression.negate());
    }
    return create(negations.build());
  }

  @Override
  protected Choice<Unifier> defaultAction(Tree tree, Unifier unifier) {
    return Choice.from(expressions())
        .flatMap((UExpression expression) ->
            expression.unify(ASTHelpers.stripParentheses(tree), unifier.fork()));
  }

  @Override
  void collectRequirements(ImmutableMap<String, UType> argTypes, TemplateRequirements out) {
    ImmutableList<UExpression> branches = expressions();
    if (branches.isEmpty()) {
      return;
    }
    TemplateRequirements intersection = new TemplateRequirements();
    collectRequirements(branches.getFirst(), argTypes, intersection);
    for (int i = 1; i < branches.size(); i++) {
      TemplateRequirements branchReqs = new TemplateRequirements();
      collectRequirements(branches.get(i), argTypes, branchReqs);
      intersection.retainAll(branchReqs);
      if (intersection.isEmpty()) {
        break;
      }
    }
    out.addAll(intersection);
  }

  @Override
  RootDispatch classifyRootDispatch() {
    RootDispatch combined = new RootDispatch();
    for (UExpression branch : expressions()) {
      RootDispatch bd = branch.classifyRootDispatch();
      if (bd.isWildcard()) {
        return RootDispatch.wildcardDispatch();
      }
      combined.merge(bd);
    }
    return combined.withParenthesized();
  }

  @Override
  public JCExpression inline(Inliner inliner) throws CouldNotResolveImportException {
    throw new UnsupportedOperationException("anyOf should not appear in an @AfterTemplate");
  }

  @Override
  public <R, D> R accept(TreeVisitor<R, D> visitor, D data) {
    return visitor.visitOther(this, data);
  }

  @Override
  public Kind getKind() {
    return Kind.OTHER;
  }
}
