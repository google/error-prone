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
import static com.google.errorprone.matchers.Matchers.isSubtypeOf;
import static com.google.errorprone.matchers.Matchers.methodHasArity;
import static com.google.errorprone.matchers.Matchers.methodIsNamed;
import static com.google.errorprone.matchers.Matchers.methodReturns;
import static com.google.errorprone.suppliers.Suppliers.BYTE_TYPE;
import static com.google.errorprone.suppliers.Suppliers.INT_TYPE;
import static com.google.errorprone.suppliers.Suppliers.VOID_TYPE;
import static com.google.errorprone.suppliers.Suppliers.arrayOf;
import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.BugPattern.StandardTags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.JUnitMatchers;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.matchers.Matchers;
import com.google.errorprone.suppliers.Supplier;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.TreePath;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.util.Name;
import javax.lang.model.element.ElementKind;

/** Checks that OutputStreams should override void write(byte[], int, int); */
@BugPattern(
    summary =
        "Please also override void write(byte[], int, int), otherwise multi-byte writes to this "
            + "output stream are likely to be slow.",
    severity = WARNING,
    tags = StandardTags.PERFORMANCE)
public class OutputStreamSlowMultibyteWrite extends BugChecker implements ClassTreeMatcher {
  private static final Matcher<ClassTree> IS_OUTPUT_STREAM = isSubtypeOf("java.io.OutputStream");
  private static final Matcher<MethodTree> WRITE_INT_METHOD =
      allOf(methodIsNamed("write"), methodReturns(VOID_TYPE), methodHasArity(1));

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    if (!IS_OUTPUT_STREAM.matches(classTree, state)) {
      return Description.NO_MATCH;
    }
    ClassSymbol thisClassSymbol = ASTHelpers.getSymbol(classTree);
    if (thisClassSymbol.getKind() != ElementKind.CLASS) {
      return Description.NO_MATCH;
    }
    MethodTree writeByteMethod =
        classTree.getMembers().stream()
            .filter(MethodTree.class::isInstance)
            .map(MethodTree.class::cast)
            .filter(m -> WRITE_INT_METHOD.matches(m, state))
            .filter(m -> isIntParameter(m, state))
            .findFirst()
            .orElse(null);
    Type byteArrayType = BYTE_ARRAY_TYPE.get(state);
    Type intType = state.getSymtab().intType;
    MethodSymbol multiByteWriteMethod =
        ASTHelpers.resolveExistingMethod(
            state,
            thisClassSymbol,
            WRITE.get(state),
            ImmutableList.of(byteArrayType, intType, intType),
            ImmutableList.of());
    boolean overridesMultiByteWrite =
        multiByteWriteMethod != null && multiByteWriteMethod.owner.equals(thisClassSymbol);
    if (writeByteMethod != null) {
      return overridesMultiByteWrite
          ? Description.NO_MATCH
          : maybeMatchWriteByte(writeByteMethod, state);
    }
    if (overridesMultiByteWrite) {
      return Description.NO_MATCH;
    }
    Type superclass = thisClassSymbol.getSuperclass();
    if (superclass == null
        || !superclass.tsym.getQualifiedName().contentEquals("java.io.FilterOutputStream")) {
      return Description.NO_MATCH;
    }
    return isInJUnitTest(state) ? Description.NO_MATCH : describeMatch(classTree);
  }

  private static boolean isIntParameter(MethodTree method, VisitorState state) {
    MethodSymbol symbol = ASTHelpers.getSymbol(method);
    return symbol != null
        && !symbol.type.getParameterTypes().isEmpty()
        && symbol.type.getParameterTypes().get(0).equals(state.getSymtab().intType);
  }

  private Description maybeMatchWriteByte(MethodTree writeByteMethod, VisitorState state) {
    return isInJUnitTest(state) ? Description.NO_MATCH : describeMatch(writeByteMethod);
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
