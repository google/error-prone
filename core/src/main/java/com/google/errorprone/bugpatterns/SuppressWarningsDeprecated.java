/*
 * Copyright 2012 The Error Prone Authors.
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

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Matchers.isType;
import static com.google.errorprone.util.ASTHelpers.getAnnotationMirror;
import static com.google.errorprone.util.AnnotationNames.SUPPRESS_WARNINGS_ANNOTATION;
import static com.google.errorprone.util.MoreAnnotations.getStrings;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.AnnotationTreeMatcher;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.AnnotationTree;

/// Find uses of SuppressWarnings with "deprecated".
///
/// @author sjnickerson@google.com (Simon Nickerson)
@BugPattern(
    summary = "Suppressing \"deprecated\" is probably a typo for \"deprecation\"",
    severity = ERROR)
public class SuppressWarningsDeprecated extends BugChecker implements AnnotationTreeMatcher {

  private static final Matcher<AnnotationTree> IS_SUPPRESS_WARNINGS =
      isType(SUPPRESS_WARNINGS_ANNOTATION);

  @Override
  public final Description matchAnnotation(AnnotationTree annotationTree, VisitorState state) {
    if (!IS_SUPPRESS_WARNINGS.matches(annotationTree, state)) {
      return Description.NO_MATCH;
    }

    ImmutableList<String> strings = getStrings(getAnnotationMirror(annotationTree), "value");
    if (!strings.contains("deprecated")) {
      return Description.NO_MATCH;
    }

    ImmutableList<String> values =
        strings.stream()
            .map(v -> v.equals("deprecated") ? "deprecation" : v)
            .map(state::getConstantExpression)
            .collect(toImmutableList());

    return describeMatch(
        annotationTree,
        SuggestedFixes.updateAnnotationArgumentValues(annotationTree, state, "value", values)
            .build());
  }
}
