/*
 * Copyright 2013 The Error Prone Authors.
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

import static com.google.errorprone.BugPattern.SeverityLevel.ERROR;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.sun.tools.javac.code.Flags.DEPRECATED;

import com.google.errorprone.BugPattern;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.MethodTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.VariableTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ErrorProneComment.ErrorProneCommentStyle;
import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.tools.javac.api.JavacTrees;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.parser.Tokens.Comment;
import com.sun.tools.javac.tree.DocCommentTable;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import javax.inject.Inject;

/// Matches the behaviour of the javac dep-ann Xlint warning.
///
/// @author cushon@google.com (Liam Miller-Cushon)
@BugPattern(
    altNames = "dep-ann",
    summary = "Item documented with a @deprecated javadoc note is not annotated with @Deprecated",
    severity = ERROR)
public class DepAnn extends BugChecker
    implements MethodTreeMatcher, ClassTreeMatcher, VariableTreeMatcher {

  private final boolean checkMarkdownJavadoc;

  @Inject
  DepAnn(ErrorProneFlags flags) {
    this.checkMarkdownJavadoc = flags.getBoolean("DepAnn:CheckMarkdownJavadoc").orElse(true);
  }

  @Override
  public Description matchMethod(MethodTree methodTree, VisitorState state) {
    return checkDeprecatedAnnotation(methodTree, getSymbol(methodTree), state);
  }

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    return checkDeprecatedAnnotation(classTree, getSymbol(classTree), state);
  }

  @Override
  public Description matchVariable(VariableTree variableTree, VisitorState state) {
    return checkDeprecatedAnnotation(variableTree, getSymbol(variableTree), state);
  }

  /// Reports a dep-ann error for a declaration if its Javadoc contains a `@deprecated` tag and the
  /// declaration is not annotated with [java.lang.Deprecated].
  private Description checkDeprecatedAnnotation(Tree tree, Symbol symbol, VisitorState state) {
    if (symbol.attribute(state.getSymtab().deprecatedType.tsym) != null) {
      return NO_MATCH;
    }

    // javac sets the DEPRECATED flag for `/** @deprecated */` comments, but not for Markdown
    // (`///`) doc comments.
    if ((symbol.flags() & DEPRECATED) == 0
        && !(checkMarkdownJavadoc && hasMarkdownDeprecatedTag(tree, state))) {
      return NO_MATCH;
    }

    return describeMatch(tree, SuggestedFix.prefixWith(tree, "@Deprecated\n"));
  }

  private static boolean hasMarkdownDeprecatedTag(Tree tree, VisitorState state) {
    DocCommentTable docComments =
        ((JCCompilationUnit) state.getPath().getCompilationUnit()).docComments;
    if (docComments == null || !docComments.hasComment((JCTree) tree)) {
      return false;
    }
    Comment comment = docComments.getComment((JCTree) tree);
    // ErrorProneCommentStyle is compatible with older JDK versions than CommentStyle.
    if (ErrorProneCommentStyle.from(comment.getStyle()) != ErrorProneCommentStyle.JAVADOC_LINE) {
      return false;
    }
    if (!comment.getText().contains("@deprecated")) {
      return false;
    }
    DocCommentTree docComment =
        JavacTrees.instance(state.context).getDocCommentTree(state.getPath());
    return docComment != null
        && docComment.getBlockTags().stream()
            .anyMatch(tag -> tag.getKind() == DocTree.Kind.DEPRECATED);
  }
}
