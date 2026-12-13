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
import static com.google.errorprone.util.ASTHelpers.constValue;
import static com.google.errorprone.util.ASTHelpers.getType;

import com.google.errorprone.BugPattern;
import com.google.errorprone.ErrorProneFlags;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.BinaryTreeMatcher;
import com.google.errorprone.fixes.Fix;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.Tree.Kind;
import com.sun.tools.javac.code.Symtab;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.code.Types;
import javax.inject.Inject;
import org.jspecify.annotations.Nullable;

/// @author bill.pugh@gmail.com (Bill Pugh)
/// @author eaftan@google.com (Eddie Aftandilian)
@BugPattern(summary = "Shift by an amount that is out of range", severity = ERROR)
public class BadShiftAmount extends BugChecker implements BinaryTreeMatcher {

  /// Matches if the left operand is an int, byte, short, or char, and the right operand is a
  /// compile-time constant that is not in the range 0-31 inclusive.
  ///
  /// In a shift expression, byte, short, and char undergo unary numeric promotion and are promoted
  /// to int. See JLS 5.6.1.
  public static final Matcher<BinaryTree> BINARY_TREE_MATCHER =
      (BinaryTree tree, VisitorState state) ->
          getOutOfRangeShiftAmount(tree, state, /* checkConstantExpressions= */ true) != null;

  private final boolean checkConstantExpressions;

  @Inject
  BadShiftAmount(ErrorProneFlags flags) {
    this.checkConstantExpressions =
        flags.getBoolean("BadShiftAmount:CheckConstantExpressions").orElse(true);
  }

  public BadShiftAmount() {
    this(ErrorProneFlags.empty());
  }

  @Override
  public Description matchBinary(BinaryTree tree, VisitorState state) {
    Long shiftAmount = getOutOfRangeShiftAmount(tree, state, checkConstantExpressions);
    if (shiftAmount == null) {
      return NO_MATCH;
    }

    /*
     * For shift amounts in [32, 63], cast the left operand to long.  Otherwise change the shift
     * amount to whatever would actually be used.
     */
    Fix fix;
    if (shiftAmount >= 32 && shiftAmount <= 63) {
      if (tree.getLeftOperand().getKind() == Kind.INT_LITERAL) {
        fix = SuggestedFix.postfixWith(tree.getLeftOperand(), "L");
      } else {
        fix = SuggestedFix.prefixWith(tree, "(long) ");
      }
    } else {
      // This is the equivalent shift distance according to JLS 15.19.
      String actualShiftDistance = Long.toString(shiftAmount & 0x1f);
      fix = SuggestedFix.replace(tree.getRightOperand(), actualShiftDistance);
    }
    return describeMatch(tree, fix);
  }

  private static @Nullable Long getOutOfRangeShiftAmount(
      BinaryTree tree, VisitorState state, boolean checkConstantExpressions) {
    switch (tree.getKind()) {
      case LEFT_SHIFT, RIGHT_SHIFT, UNSIGNED_RIGHT_SHIFT -> {}
      default -> {
        return null;
      }
    }

    Type leftType = getType(tree.getLeftOperand());
    Types types = state.getTypes();
    Symtab symtab = state.getSymtab();
    if (!types.isSameType(leftType, symtab.intType)
        && !types.isSameType(leftType, symtab.byteType)
        && !types.isSameType(leftType, symtab.shortType)
        && !types.isSameType(leftType, symtab.charType)) {
      return null;
    }

    ExpressionTree rightOperand = tree.getRightOperand();
    Number rightValue =
        checkConstantExpressions
            ? constValue(rightOperand, Number.class)
            : (rightOperand instanceof LiteralTree literalTree
                    && literalTree.getValue() instanceof Number number
                ? number
                : null);
    if (rightValue == null) {
      return null;
    }

    long shiftAmount = rightValue.longValue();
    return (shiftAmount < 0 || shiftAmount > 31) ? shiftAmount : null;
  }
}
