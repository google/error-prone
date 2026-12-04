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

import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.matchers.Matchers.allOf;
import static com.google.errorprone.matchers.Matchers.hasAnnotation;
import static com.google.errorprone.matchers.Matchers.isSameType;
import static com.google.errorprone.matchers.Matchers.isSubtypeOf;
import static com.google.errorprone.matchers.Matchers.methodHasParameters;
import static com.google.errorprone.matchers.Matchers.methodIsNamed;
import static com.google.errorprone.matchers.Matchers.methodReturns;
import static com.google.errorprone.suppliers.Suppliers.BYTE_TYPE;
import static com.google.errorprone.suppliers.Suppliers.INT_TYPE;
import static com.google.errorprone.suppliers.Suppliers.VOID_TYPE;
import static com.google.errorprone.suppliers.Suppliers.arrayOf;
import static com.google.errorprone.util.ASTHelpers.hasClassName;
import static javax.lang.model.element.Modifier.ABSTRACT;

import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.StandardTags;
import com.google.errorprone.ClassName;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.JUnitMatchers;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.suppliers.Supplier;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.util.Name;
import javax.lang.model.element.ElementKind;

/// Checks for output streams that inherit a byte-at-a-time bulk write.
@BugPattern(
    summary =
        "Please also override void write(byte[], int, int), otherwise multi-byte writes to this "
            + "output stream are likely to be slow.",
    severity = WARNING,
    tags = StandardTags.PERFORMANCE)
public class OutputStreamSlowMultibyteWrite extends BugChecker implements ClassTreeMatcher {

  private static final ClassName OUTPUT_STREAM = ClassName.of("java.io.OutputStream");
  private static final ClassName FILTER_OUTPUT_STREAM = ClassName.of("java.io.FilterOutputStream");
  private static final Matcher<ClassTree> IS_OUTPUT_STREAM = isSubtypeOf(OUTPUT_STREAM);
  private static final Matcher<ClassTree> IS_FILTER_OUTPUT_STREAM =
      isSubtypeOf(FILTER_OUTPUT_STREAM);
  private static final Matcher<MethodTree> WRITE_INT_METHOD =
      allOf(
          methodIsNamed("write"),
          methodReturns(VOID_TYPE),
          methodHasParameters(isSameType(INT_TYPE)));

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    if (!IS_OUTPUT_STREAM.matches(classTree, state)) {
      return Description.NO_MATCH;
    }
    ClassSymbol classSymbol = ASTHelpers.getSymbol(classTree);
    if (classSymbol.getKind() != ElementKind.CLASS
        || classSymbol.getModifiers().contains(ABSTRACT)) {
      return Description.NO_MATCH;
    }
    MethodTree writeInt =
        classTree.getMembers().stream()
            .filter(MethodTree.class::isInstance)
            .map(MethodTree.class::cast)
            .filter(m -> WRITE_INT_METHOD.matches(m, state))
            .findFirst()
            .orElse(null);
    Type intType = state.getSymtab().intType;
    if (writeInt == null && !IS_FILTER_OUTPUT_STREAM.matches(classTree, state)) {
      MethodSymbol inheritedWriteInt =
          ASTHelpers.resolveExistingMethod(
              state, classSymbol, WRITE.get(state), ImmutableList.of(intType), ImmutableList.of());
      if (inheritedWriteInt == null
          || !inheritedWriteInt.owner.getModifiers().contains(ABSTRACT)
          || isSuppressed(inheritedWriteInt, state)) {
        return Description.NO_MATCH;
      }
    }

    MethodSymbol bulkWrite =
        ASTHelpers.resolveExistingMethod(
            state,
            classSymbol,
            WRITE.get(state),
            ImmutableList.of(BYTE_ARRAY_TYPE.get(state), intType, intType),
            ImmutableList.of());
    if (bulkWrite == null
        || !(hasClassName(bulkWrite.owner, OUTPUT_STREAM, state)
            || hasClassName(bulkWrite.owner, FILTER_OUTPUT_STREAM, state))
        || isInJUnitTest(state)) {
      return Description.NO_MATCH;
    }
    if (writeInt == null) {
      return describeMatch(classTree);
    }
    return isSuppressed(writeInt, state) ? Description.NO_MATCH : describeMatch(writeInt);
  }

  private static boolean isInJUnitTest(VisitorState state) {
    TreePath enclosingPath =
        ASTHelpers.findPathFromEnclosingNodeToTopLevel(state.getPath(), ClassTree.class);
    while (enclosingPath != null) {
      ClassTree klazz = (ClassTree) enclosingPath.getLeaf();
      if (JUnitMatchers.isTestCaseDescendant.matches(klazz, state)
          || hasAnnotation(JUnitMatchers.JUNIT4_RUN_WITH_ANNOTATION).matches(klazz, state)) {
        return true;
      }
      enclosingPath =
          ASTHelpers.findPathFromEnclosingNodeToTopLevel(enclosingPath, ClassTree.class);
    }
    return false;
  }

  private static final Supplier<Name> WRITE = VisitorState.memoize(state -> state.getName("write"));
  private static final Supplier<Type> BYTE_ARRAY_TYPE = arrayOf(BYTE_TYPE);
}
