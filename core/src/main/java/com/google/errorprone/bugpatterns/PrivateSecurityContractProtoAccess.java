/*
 * Copyright 2017 The Error Prone Authors.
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

import static com.google.errorprone.BugPattern.LinkType.NONE;
import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.instanceMethod;
import static com.google.errorprone.matchers.Matchers.not;
import static com.google.errorprone.matchers.Matchers.packageStartsWith;
import static com.google.errorprone.util.ASTHelpers.getSymbol;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.MethodInvocationTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.util.Name;

/// Check for disallowed access to private_do_not_access_or_else proto fields.
@BugPattern(
    summary =
        "Access to a private protocol buffer field is forbidden. This protocol buffer carries"
            + " a security contract, and can only be created using an approved library."
            + " Direct access to the fields is forbidden.",
    severity = ERROR,
    linkType = NONE)
public class PrivateSecurityContractProtoAccess extends BugChecker
    implements MethodInvocationTreeMatcher {

  private static final String PRIVATE_DO_NOT_ACCESS_OR_ELSE = "PrivateDoNotAccessOrElse";

  private static final Matcher<MethodInvocationTree> SAFEHTML_PRIVATE_FIELD_ACCESS =
      allOf(
          createFieldMatcher(
              "com.google.common.html.types.SafeHtmlProto",
              "com.google.common.html.types.SafeUrlProto",
              "com.google.common.html.types.TrustedResourceUrlProto",
              "com.google.common.html.types.SafeScriptProto",
              "com.google.common.html.types.SafeStyleProto",
              "com.google.common.html.types.SafeStyleSheetProto"),
          not(packageStartsWith("com.google.common.html.types")));

  private static final String MESSAGE = "Forbidden access to a private proto field. See ";
  private static final String SAFEHTML_LINK =
      "https://github.com/google/safe-html-types/blob/master/doc/safehtml-types.md#protocol-buffer-conversion";

  // Matches instance methods on the given proto classes and their Builders.
  private static Matcher<ExpressionTree> createFieldMatcher(String... classNames) {
    ImmutableList.Builder<String> classes = ImmutableList.builder();
    for (String className : classNames) {
      classes.add(className, className + ".Builder");
    }
    return instanceMethod().onExactClassAny(classes.build()).withAnyName();
  }

  private Description buildErrorMessage(MethodInvocationTree tree, String link) {
    Description.Builder description = buildDescription(tree);
    String message = MESSAGE + link + ".";
    description.setMessage(message);
    return description.build();
  }

  @Override
  public Description matchMethodInvocation(MethodInvocationTree tree, VisitorState state) {
    MethodSymbol sym = getSymbol(tree);
    if (sym.isStatic()) {
      return Description.NO_MATCH;
    }
    Name name = sym.getSimpleName();
    if (name.length() < PRIVATE_DO_NOT_ACCESS_OR_ELSE.length()
        || !name.toString().contains(PRIVATE_DO_NOT_ACCESS_OR_ELSE)) {
      return Description.NO_MATCH;
    }
    if (SAFEHTML_PRIVATE_FIELD_ACCESS.matches(tree, state)) {
      return buildErrorMessage(tree, SAFEHTML_LINK);
    }
    return Description.NO_MATCH;
  }
}
