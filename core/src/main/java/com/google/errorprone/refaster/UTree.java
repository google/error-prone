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

import com.google.common.collect.ImmutableMap;
import com.sun.source.tree.Tree;
import com.sun.source.util.SimpleTreeVisitor;
import com.sun.tools.javac.tree.JCTree;
import org.jspecify.annotations.Nullable;

/// A serializable representation of a template syntax tree which can be unified with a target AST
/// and inlined based on a set of substitutions.
///
/// @param <T> The type this tree inlines to.
/// @author Louis Wasserman (lowasser@google.com)
public abstract class UTree<T extends JCTree> extends SimpleTreeVisitor<Choice<Unifier>, Unifier>
    implements Unifiable<Tree>, Inlineable<T>, Tree {
  private static final long serialVersionUID = 0;

  @Override
  public Choice<Unifier> unify(@Nullable Tree target, Unifier unifier) {
    return (target != null) ? target.accept(this, unifier) : Choice.<Unifier>none();
  }

  @Override
  protected Choice<Unifier> defaultAction(Tree node, Unifier unifier) {
    return Choice.none();
  }

  /**
   * Appends AST-level requirements that any AST matching this template node must satisfy.
   *
   * <p>Defaults to no-op so unimplemented or newly added node types fail safe (only losing
   * pre-filtering pruning, never dropping matches).
   */
  void collectRequirements(ImmutableMap<String, UType> argTypes, TemplateRequirements out) {}

  static void collectRequirements(
      @Nullable Tree tree, ImmutableMap<String, UType> argTypes, TemplateRequirements out) {
    if (tree instanceof UTree<?> uTree) {
      uTree.collectRequirements(argTypes, out);
    } else if (tree instanceof UIf uIf) {
      uIf.collectRequirements(argTypes, out);
    }
  }

  static void collectRequirements(
      @Nullable Iterable<? extends Tree> trees,
      ImmutableMap<String, UType> argTypes,
      TemplateRequirements out) {
    if (trees != null) {
      for (Tree tree : trees) {
        collectRequirements(tree, argTypes, out);
      }
    }
  }

  /**
   * Returns the single {@link Kind} that a matching statement must have, or {@code null} if the
   * statement can match multiple kinds (or is unimplemented, failing safe to wildcard dispatch).
   */
  static @Nullable Kind requiredStatementKind(UStatement stmt) {
    // NOMUTANTS -- Perf dispatch hint; returning null falls back to wildcard dispatch identically.
    if (stmt instanceof USimpleStatement simpleStmt) {
      return simpleStmt.requiredStatementKind();
    }
    if (stmt instanceof UIf uIf) {
      return uIf.requiredStatementKind();
    }
    return null;
  }
}
