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

import static com.google.common.collect.ImmutableList.toImmutableList;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.util.ASTHelpers.getAnnotations;
import static com.google.errorprone.util.ASTHelpers.getAnnotationsWithSimpleName;
import static com.google.errorprone.util.ASTHelpers.getGeneratedBy;
import static com.google.errorprone.util.ASTHelpers.getStartPosition;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.hasExplicitSource;
import static com.google.errorprone.util.ASTHelpers.isEnumConstant;

import com.google.common.base.CharMatcher;
import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.bugpatterns.BugChecker.EmptyStatementTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ErrorProneToken;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.EmptyStatementTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.parser.Tokens;

/// A [BugChecker]; see the associated [BugPattern] annotation for details.
@BugPattern(
    summary = "Unnecessary semicolons should be omitted. For empty block statements, prefer {}.",
    severity = WARNING)
public final class UnnecessarySemicolon extends BugChecker
    implements EmptyStatementTreeMatcher, ClassTreeMatcher {

  @Override
  public Description matchEmptyStatement(EmptyStatementTree tree, VisitorState state) {
    if (state.getPath().getParentPath().getLeaf() instanceof StatementTree parent) {
      switch (parent.getKind()) {
        case BLOCK, CASE -> {}
        default -> {
          // Don't remove empty statements that aren't inside blocks, to avoid rewriting e.g.:
          // while (true) ;
          return describeMatch(tree, SuggestedFix.replace(tree, "{}"));
        }
      }
    }
    return describeMatch(
        tree,
        deleteWithLeadingWhitespace(getStartPosition(tree), state.getEndPosition(tree), state));
  }

  @Override
  public Description matchClass(ClassTree tree, VisitorState state) {
    // Generated members can have source positions that overlap explicit declarations.
    ImmutableList<? extends Tree> members =
        tree.getMembers().stream()
            .filter(
                member -> hasExplicitSource(member, state) && !isSyntheticGeneratedMember(member))
            .collect(toImmutableList());
    for (int i = 0; i < members.size(); i++) {
      Tree current = members.get(i);
      int from = state.getEndPosition(current);
      int to;
      if (i == members.size() - 1) {
        if (isEnumConstant(current)) {
          // Tolerate extra ; after a list of enum constants
          // enum E { ONE; }
          continue;
        }
        to = state.getEndPosition(tree);
      } else {
        Tree next = members.get(i + 1);
        if (isEnumConstant(current) && !isEnumConstant(next)) {
          // semicolons are required between enum constants and other declarations:
          // enum E {
          //   ONE;
          //   int x;
          // }
          continue;
        }
        to = getStartPosition(next);
      }
      if (from > to) {
        // multi-variable declarations like `int x, y;` get desugared into two declarations with
        // overlapping start and end positions
        continue;
      }
      ImmutableList<ErrorProneToken> tokens = state.getOffsetTokens(from, to);
      for (ErrorProneToken token : tokens) {
        if (token.kind() != Tokens.TokenKind.SEMI) {
          // A declaration annotated with @Generated may still be present in the source.
          // Do not scan into that declaration and remove its required semicolons.
          break;
        }
        state.reportMatch(
            describeMatch(
                current, deleteWithLeadingWhitespace(token.pos(), token.endPos(), state)));
      }
    }
    return NO_MATCH;
  }

  private static boolean isSyntheticGeneratedMember(Tree tree) {
    Symbol symbol = getSymbol(tree);
    if (symbol == null || getGeneratedBy(symbol).isEmpty()) {
      return false;
    }
    for (AnnotationTree annotation :
        getAnnotationsWithSimpleName(getAnnotations(tree), "Generated")) {
      // Lombok gives the inserted annotation and its type the same borrowed position. In source
      // code, the type starts after the '@' token, and the member should still bound the scan.
      int start = getStartPosition(annotation);
      if (start >= 0 && start < getStartPosition(annotation.getAnnotationType())) {
        return false;
      }
    }
    return true;
  }

  private static final CharMatcher WHITESPACE = CharMatcher.whitespace();

  // google-java-format partial formatting doesn't handle deletion-only changes,
  // so remove leading whitespace as well.
  private static SuggestedFix deleteWithLeadingWhitespace(int start, int end, VisitorState state) {
    CharSequence source = state.getSourceCode();
    while (WHITESPACE.matches(source.charAt(start - 1))) {
      start--;
    }
    return SuggestedFix.replace(start, end, "");
  }
}
