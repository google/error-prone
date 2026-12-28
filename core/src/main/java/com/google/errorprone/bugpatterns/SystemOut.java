/*
 * Copyright 2020 The Error Prone Authors.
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
import static com.google.errorprone.matchers.Matchers.anyOf;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.staticMethod;
import static com.google.errorprone.matchers.field.FieldMatchers.staticField;

import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.StandardTags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.MemberReferenceTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MemberSelectTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;

/// A [BugChecker]; see the associated [BugPattern] annotation for details.
@BugPattern(
    summary =
        "Production code should not print to standard out or standard error. Standard out and"
            + " standard error should only be used for debugging.",
    severity = WARNING,
    tags = StandardTags.LIKELY_ERROR)
public final class SystemOut extends BugChecker
    implements MethodInvocationTreeMatcher, MemberSelectTreeMatcher, MemberReferenceTreeMatcher {

  private static final Matcher<ExpressionTree> BAD_FIELDS =
      staticField().onClass("java.lang.System").namedAnyOf("out", "err");

  private static final Matcher<ExpressionTree> BAD_METHODS =
      anyOf(
          staticMethod().onClass("java.lang.IO").namedAnyOf("print", "println"),
          staticMethod().onClass("java.lang.Thread").named("dumpStack").withNoParameters(),
          instanceMethod()
              .onDescendantOf("java.lang.Throwable")
              .named("printStackTrace")
              .withNoParameters());

  @Override
  public Description matchMemberSelect(MemberSelectTree tree, VisitorState state) {
    return BAD_FIELDS.matches(tree, state) ? describeMatch(tree) : NO_MATCH;
  }

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    return BAD_METHODS.matches(tree, state) ? describeMatch(tree) : NO_MATCH;
  }

  @Override
  public Description matchMemberReference(MemberReferenceTree tree, VisitorState state) {
    return BAD_METHODS.matches(tree, state) ? describeMatch(tree) : NO_MATCH;
  }
}
