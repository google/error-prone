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

import static com.google.errorprone.BugPattern.SeverityLevel.SUGGESTION;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.matchers.Matchers.equalsMethodDeclaration;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.isCastable;
import static com.google.errorprone.util.ASTHelpers.stripParentheses;
import static com.sun.tools.javac.code.TypeTag.CLASS;

import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.InstanceOfTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.InstanceOfTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.tools.javac.code.Type;

@BugPattern(
    summary = "An equals method tests its parameter against an unrelated class",
    severity = SUGGESTION)
public final class EqualsUnrelatedType extends BugChecker implements InstanceOfTreeMatcher {

  @Override
  public Description matchInstanceOf(InstanceOfTree tree, VisitorState state) {
    if (!(state.findEnclosing(MethodTree.class, ClassTree.class, LambdaExpressionTree.class)
            instanceof MethodTree method)
        || !equalsMethodDeclaration().matches(method, state)
        || getSymbol(stripParentheses(tree.getExpression()))
            != getSymbol(method.getParameters().getFirst())) {
      return NO_MATCH;
    }

    Type testedType = getType(tree.getType() != null ? tree.getType() : tree.getPattern());
    if (testedType == null
        || !testedType.hasTag(CLASS)
        || testedType.isInterface()
        || isCastable(getSymbol(method).owner.type, testedType, state)) {
      return NO_MATCH;
    }

    return buildDescription(tree)
        .setMessage(
            "This equals method tests its parameter against the unrelated class " + testedType)
        .build();
  }
}
