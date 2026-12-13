/*
 * Copyright 2013 The Error Prone Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

package com.google.errorprone.refaster;

import com.sun.source.tree.ExpressionTree;
import com.sun.tools.javac.tree.JCTree.JCExpression;

/// [UTree] version of [ExpressionTree].
///
/// @author lowasser@google.com (Louis Wasserman)
public abstract class UExpression extends UTree<JCExpression> implements ExpressionTree {
  private static final long serialVersionUID = 0;

  public UExpression negate() {
    return UUnary.create(Kind.LOGICAL_COMPLEMENT, this);
  }

  /**
   * Classifies which AST node kinds (and method names) this expression can match at template root.
   *
   * <p>Defaults to wildcard so unimplemented or newly added expression types fail safe.
   */
  RootDispatch classifyRootDispatch() {
    return RootDispatch.wildcardDispatch();
  }
}
