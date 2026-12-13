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
import static com.google.common.collect.ImmutableSet.toImmutableSet;
import static com.google.common.collect.Iterables.getLast;
import static com.google.errorprone.util.ASTHelpers.constValue;
import static com.google.errorprone.util.ASTHelpers.getStartPosition;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.isSwitchDefault;
import static com.google.errorprone.util.ASTHelpers.sameVariable;
import static com.google.errorprone.util.ASTHelpers.stripParentheses;
import static com.google.errorprone.util.Reachability.CanCompleteNormallyPatch.CANNOT_COMPLETE_NORMALLY_ANALYZE_INSIDE;
import static com.google.errorprone.util.Reachability.CanCompleteNormallyPatch.CANNOT_COMPLETE_NORMALLY_SKIP_INSIDE;
import static com.sun.source.tree.Tree.Kind.EXPRESSION_STATEMENT;
import static com.sun.source.tree.Tree.Kind.RETURN;
import static com.sun.source.tree.Tree.Kind.THROW;
import static java.util.Collections.disjoint;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.errorprone.VisitorState;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.util.ASTHelpers;
import com.google.errorprone.util.ErrorProneComment;
import com.google.errorprone.util.Reachability;
import com.google.errorprone.util.Reachability.CanCompleteNormallyPatch;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.PatternCaseLabelTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.Tree.Kind;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.TypeSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCAssign;
import com.sun.tools.javac.tree.JCTree.JCAssignOp;
import com.sun.tools.javac.tree.Pretty;
import java.io.StringWriter;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import javax.lang.model.element.ElementKind;
import org.jspecify.annotations.Nullable;

/// Utility methods for refactoring switches.
public final class SwitchUtils {
  static final ImmutableSet<Kind> KINDS_RETURN_OR_THROW = ImmutableSet.of(THROW, RETURN);
  // Braces are not required if there is exactly one statement on the right hand of the arrow, and
  // it's either an ExpressionStatement or a Throw. Refer to JLS 14 §14.11.1
  static final ImmutableSet<Kind> KINDS_CONVERTIBLE_WITHOUT_BRACES =
      ImmutableSet.of(THROW, EXPRESSION_STATEMENT);

  private static final String EQUALS_STRING = "=";
  static final String REMOVE_DEFAULT_CASE_SHORT_DESCRIPTION =
      "Remove default case because all enum values handled";

  /// Tri-state of whether the if-chain is valid, invalid, or possibly valid for conversion to a
  /// switch.
  enum Validity {
    MAYBE_VALID,
    INVALID,
    VALID
  }

  /// Tri-state to represent whether cases within a single switch statement meet an (unspecified)
  /// qualification predicate
  enum CaseQualifications {
    NO_CASES_ASSESSED,
    ALL_CASES_QUALIFY,
    SOME_OR_ALL_CASES_DONT_QUALIFY
  }

  /// The kind of null/default cases included within a single CaseTree.
  ///
  /// This enum is used to classify whether a CaseTree includes a null and/or default. Referencing
  /// JLS 21 §14.11.1, the `SwitchLabel:` production has specific rules applicable to null/default
  /// cases: `case null, [default]` and `default`. All other scenarios are lumped into KIND_NEITHER.
  enum NullDefaultKind {
    KIND_NULL_AND_DEFAULT,
    KIND_DEFAULT,
    KIND_NULL,
    KIND_NEITHER
  }

  /// Renders the Java source code for a \[compound\] assignment operator. The parameter must be
  /// either an `AssignmentTree` or a `CompoundAssignmentTree`.
  static String renderJavaSourceOfAssignment(ExpressionTree tree) {
    // Simple assignment tree?
    if (tree instanceof JCAssign) {
      return EQUALS_STRING;
    }

    // Invariant: must be a compound assignment tree
    JCAssignOp jcAssignOp = (JCAssignOp) tree;
    Pretty pretty = new Pretty(new StringWriter(), /* sourceOutput= */ true);
    return pretty.operatorName(jcAssignOp.getTag().noAssignOp()) + EQUALS_STRING;
  }

  /// Render the supplied comments, separated by newlines.
  static String renderComments(ImmutableList<ErrorProneComment> comments) {
    return comments.stream()
        .map(ErrorProneComment::getText)
        .filter(commentText -> !commentText.isEmpty())
        .collect(joining("\n"));
  }

  /// Retrieves a list of all statements (if any) preceding the current path, if any.
  static ImmutableList<StatementTree> getPrecedingStatementsInBlock(VisitorState state) {
    TreePath path = state.getPath();
    if (!(path.getParentPath().getLeaf() instanceof BlockTree blockTree)) {
      return ImmutableList.of();
    }
    var statements = blockTree.getStatements();
    return ImmutableList.copyOf(statements.subList(0, statements.indexOf(path.getLeaf())));
  }

  static Optional<VariableTree> findCombinableVariableTree(
      ExpressionTree assignmentTarget,
      ImmutableList<StatementTree> precedingStatements,
      VisitorState state) {
    // Don't try to combine when multiple variables are declared together
    if (precedingStatements.isEmpty()
        || !precedingTwoStatementsNotInSameVariableDeclaratorList(precedingStatements)) {
      return Optional.empty();
    }
    if (!(getLast(precedingStatements) instanceof VariableTree variableTree)) {
      return Optional.empty();
    }
    if (variableTree.getInitializer() != null
        && !isSafeToElideInitializer(variableTree.getInitializer())) {
      return Optional.empty();
    }
    // If we are reading the initialized value in the switch block, we can't remove it
    if (!noReadsOfVariable(ASTHelpers.getSymbol(variableTree), state)) {
      return Optional.empty();
    }
    // The variable and the switch's assignment must be compatible
    if (!isVariableCompatibleWithAssignment(assignmentTarget, variableTree)) {
      return Optional.empty();
    }
    return Optional.of(variableTree);
  }

  /// Returns true if `initializer` is safe to elide as a dead store.
  ///
  /// Restricted to JLS constant expressions, `null` literals, and type-qualified or bare enum
  /// constant references. General identifiers and member selects are excluded because they can
  /// throw on unboxing, drop `volatile` reads, evaluate side-effecting receivers, or introduce
  /// unused-variable warnings. Enum constant references can technically trigger `<clinit>`, which
  /// we accept pragmatically.
  private static boolean isSafeToElideInitializer(ExpressionTree initializer) {
    ExpressionTree unwrapped = stripParentheses(initializer);
    if (constValue(unwrapped) != null) {
      return true;
    }
    return switch (unwrapped) {
      case LiteralTree literal -> literal.getKind() == Kind.NULL_LITERAL;
      case IdentifierTree identifier -> ASTHelpers.isEnumConstant(identifier);
      case MemberSelectTree memberSelect ->
          ASTHelpers.isEnumConstant(memberSelect)
              && getSymbol(memberSelect.getExpression()) instanceof TypeSymbol;
      default -> false;
    };
  }

  static boolean isEnumValue(ExpressionTree expression, VisitorState state) {
    Type type = ASTHelpers.getType(expression);
    if (type == null) {
      return false;
    }
    return type.asElement().getKind() == ElementKind.ENUM;
  }

  /// Determines whether local variable `symbol` has no reads within the scope of the
  /// `VisitorState`. (Writes to the variable are ignored.)
  private static boolean noReadsOfVariable(VarSymbol symbol, VisitorState state) {
    Set<VarSymbol> referencedLocalVariables = new HashSet<>();
    new TreePathScanner<Void, Void>() {

      @Override
      public Void visitAssignment(AssignmentTree tree, Void unused) {
        if (tree.getVariable() instanceof IdentifierTree) {
          // Bare assignments are pure writes to the variable, reads happen only on RHS
          return scan(tree.getExpression(), null);
        }
        return super.visitAssignment(tree, null);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree memberSelect, Void unused) {
        handle(memberSelect);
        return super.visitMemberSelect(memberSelect, null);
      }

      @Override
      public Void visitIdentifier(IdentifierTree identifier, Void unused) {
        handle(identifier);
        return super.visitIdentifier(identifier, null);
      }

      void handle(Tree tree) {
        var symbol = getSymbol(tree);
        if (symbol instanceof VarSymbol varSymbol) {
          referencedLocalVariables.add(varSymbol);
        }
      }
    }.scan(state.getPath(), null);

    return !referencedLocalVariables.contains(symbol);
  }

  /// Determines whether the last two preceding statements are not variable declarations within the
  /// same VariableDeclaratorList, for example `int x, y;`. VariableDeclaratorLists are defined in
  /// e.g. JLS 21 § 14.4. Precondition: all preceding statements are taken from the same
  /// `BlockTree`.
  private static boolean precedingTwoStatementsNotInSameVariableDeclaratorList(
      List<StatementTree> precedingStatements) {

    if (precedingStatements.size() < 2) {
      return true;
    }

    StatementTree secondToLastStatement = precedingStatements.get(precedingStatements.size() - 2);
    StatementTree lastStatement = Iterables.getLast(precedingStatements);
    if (!(secondToLastStatement instanceof VariableTree variableTree1)
        || !(lastStatement instanceof VariableTree variableTree2)) {
      return true;
    }

    // Start positions will vary if the variable declarations are in the same
    // VariableDeclaratorList.
    return getStartPosition(variableTree1) != getStartPosition(variableTree2);
  }

  /// Determines whether a variable definition is compatible with an assignment target (e.g. of a
  /// switch statement). Compatibility means that the assignment is being made to to the same
  /// variable that is being defined.
  private static boolean isVariableCompatibleWithAssignment(
      ExpressionTree assignmentTarget, VariableTree variableDefinition) {
    Symbol assignmentTargetSymbol = getSymbol(assignmentTarget);
    Symbol definedSymbol = ASTHelpers.getSymbol(variableDefinition);

    return Objects.equals(assignmentTargetSymbol, definedSymbol);
  }

  /// Returns the statements on the RHS of a [CaseTree], if any exist, otherwise an empty list. If
  /// the only statement is a block statement, return the block's inner statements instead,
  /// unwrapping multiple blocks if needed.
  static ImmutableList<StatementTree> getStatements(CaseTree caseTree) {
    Tree at = caseTree.getBody();

    while (at instanceof BlockTree bt) {
      if (bt.getStatements().size() == 1) {
        at = bt.getStatements().get(0);
      } else {
        break;
      }
    }

    return switch (at) {
      case BlockTree blockTree -> ImmutableList.copyOf(blockTree.getStatements());
      case StatementTree statementTree -> ImmutableList.of(statementTree);
      case null, default -> ImmutableList.of();
    };
  }

  /// Returns whether the switch statement covers all possible values of the enum.
  static boolean isSwitchCoveringAllEnumValues(Set<String> handledEnumValues, Type switchType) {
    // Handles switching on enum only (map is bijective)
    if (switchType.asElement().getKind() != ElementKind.ENUM) {
      // Give up on search
      return false;
    }
    return handledEnumValues.containsAll(ASTHelpers.enumValues(switchType.asElement()));
  }

  private static Tree skipLabel(JCTree tree) {
    return tree.hasTag(JCTree.Tag.LABELLED) ? ((JCTree.JCLabeledStatement) tree).body : tree;
  }

  /// Determines whether any `continue` statements that jump out of the `tree` are present within
  /// the `tree`.
  static boolean hasContinueOutOfTree(Tree tree, VisitorState state) {
    Boolean result =
        new TreeScanner<Boolean, Void>() {
          @Override
          public Boolean visitContinue(ContinueTree continueTree, Void unused) {
            Tree continueTarget =
                skipLabel(requireNonNull(((JCTree.JCContinue) continueTree).target));
            // If the continue transfers control to somewhere above the switch, it is jumping out
            var pathIterator = state.getPath().iterator();
            for (Tree at = tree; pathIterator.hasNext(); at = pathIterator.next()) {
              if (at == continueTarget) {
                return true;
              }
            }
            return false;
          }

          @Override
          public Boolean reduce(@Nullable Boolean left, @Nullable Boolean right) {
            return Objects.equals(left, true) || Objects.equals(right, true);
          }
        }.scan(tree, null);

    return Objects.equals(result, true);
  }

  /// Determines whether any `break` statements that jump out of the `tree` are present within the
  /// `tree`.
  static boolean hasBreakOutOfTree(Tree tree, VisitorState state) {
    Boolean result =
        new TreeScanner<Boolean, Void>() {
          @Override
          public Boolean visitBreak(BreakTree breakTree, Void unused) {
            Tree breakTarget = skipLabel(requireNonNull(((JCTree.JCBreak) breakTree).target));
            // If the break transfers control to somewhere above the tree, it is jumping out.
            var pathIterator = state.getPath().iterator();
            for (Tree at = tree; pathIterator.hasNext(); at = pathIterator.next()) {
              if (at == breakTarget) {
                return true;
              }
            }
            return false;
          }

          @Override
          public Boolean reduce(@Nullable Boolean left, @Nullable Boolean right) {
            return Objects.equals(left, true) || Objects.equals(right, true);
          }
        }.scan(tree, null);
    return Objects.equals(result, true);
  }

  /// In a switch with multiple assignments, determine whether a subsequent assignment target is
  /// compatible with the first assignment target, i.e. whether both refer to the same variable.
  ///
  /// Comparing the symbols of the targets is not enough: `a.x` and `b.x` have the same symbol, but
  /// are different variables.
  static boolean isCompatibleWithFirstAssignment(
      Optional<ExpressionTree> assignmentTargetOptional,
      Optional<ExpressionTree> caseAssignmentTargetOptional) {

    if (assignmentTargetOptional.isEmpty() || caseAssignmentTargetOptional.isEmpty()) {
      return false;
    }

    // For assignment targets that are not identifiers or field accesses (such as array accesses),
    // multiple assignments are not currently supported
    return sameVariable(assignmentTargetOptional.get(), caseAssignmentTargetOptional.get());
  }

  /// Renders all comments of the supplied `variableTree` into a list of Strings, in code order.
  static ImmutableList<String> renderVariableTreeComments(
      VariableTree variableTree, VisitorState state) {
    return state.getTokensForNode(variableTree).stream()
        .flatMap(errorProneToken -> errorProneToken.comments().stream())
        .filter(comment -> !comment.getText().isEmpty())
        .map(ErrorProneComment::getText)
        .collect(toImmutableList());
  }

  /// Renders all annotations of the supplied `variableTree` into a list of Strings, in code order.
  static ImmutableList<String> renderVariableTreeAnnotations(
      VariableTree variableTree, VisitorState state) {
    return variableTree.getModifiers().getAnnotations().stream()
        .map(state::getSourceForNode)
        .collect(toImmutableList());
  }

  /// Renders the flags of the supplied variable declaration, such as "final", into a single
  /// space-separated String.
  static String renderVariableTreeFlags(VariableTree variableTree) {
    StringBuilder flagsBuilder = new StringBuilder();
    if (!variableTree.getModifiers().getFlags().isEmpty()) {
      flagsBuilder.append(
          variableTree.getModifiers().getFlags().stream()
              .map(flag -> flag + " ")
              .collect(joining("")));
    }
    return flagsBuilder.toString();
  }

  /// Prints source for all expressions in a given `case`, separated by commas, or the pattern and
  /// guard (if present).
  static String printCaseExpressionsOrPatternAndGuard(CaseTree caseTree, VisitorState state) {
    if (!hasCasePattern(caseTree)) {
      return caseTree.getExpressions().stream().map(state::getSourceForNode).collect(joining(", "));
    }
    // Currently, `case`s can only have a single pattern, however the compiler's class structure
    // does not reflect this restriction.
    StringBuilder sb =
        new StringBuilder(
            caseTree.getLabels().stream().map(state::getSourceForNode).collect(joining(", ")));
    if (caseTree.getGuard() != null) {
      sb.append(" when ").append(state.getSourceForNode(caseTree.getGuard())).append(" ");
    }
    return sb.toString();
  }

  static boolean hasCasePattern(CaseTree caseTree) {
    return caseTree.getLabels().stream()
        .anyMatch(caseLabelTree -> caseLabelTree instanceof PatternCaseLabelTree);
  }

  /// Determines whether the supplied `caseTree` case contains `case null` and/or `default`.
  static NullDefaultKind analyzeCaseForNullAndDefault(CaseTree caseTree) {
    boolean hasDefault = isSwitchDefault(caseTree);
    boolean hasNull =
        caseTree.getExpressions().stream()
            .anyMatch(expression -> expression.getKind().equals(Tree.Kind.NULL_LITERAL));

    if (hasNull && hasDefault) {
      return NullDefaultKind.KIND_NULL_AND_DEFAULT;
    } else if (hasNull) {
      return NullDefaultKind.KIND_NULL;
    } else if (hasDefault) {
      return NullDefaultKind.KIND_DEFAULT;
    }

    return NullDefaultKind.KIND_NEITHER;
  }

  /// Renders the Java source prefix needed for the supplied `nullDefaultKind`, incorporating
  /// whether the `default` case should be removed.
  static String renderNullDefaultKindPrefix(
      NullDefaultKind nullDefaultKind, boolean removeDefault) {

    return switch (nullDefaultKind) {
      case KIND_NULL_AND_DEFAULT -> removeDefault ? "case null" : "case null, default";
      case KIND_NULL -> "case null";
      case KIND_DEFAULT -> removeDefault ? "" : "default";
      case KIND_NEITHER -> "case ";
    };
  }

  public static Set<VarSymbol> getReferencedLocalVariablesInTree(Tree tree) {
    Set<VarSymbol> referencedLocalVariables = new HashSet<>();
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitMemberSelect(MemberSelectTree memberSelect, Void unused) {
        handle(memberSelect);
        return super.visitMemberSelect(memberSelect, null);
      }

      @Override
      public Void visitIdentifier(IdentifierTree identifier, Void unused) {
        handle(identifier);
        return super.visitIdentifier(identifier, null);
      }

      private void handle(Tree tree) {
        var symbol = getSymbol(tree);
        if (symbol instanceof VarSymbol varSymbol) {
          referencedLocalVariables.add(varSymbol);
        }
      }
    }.scan(tree, null);
    return referencedLocalVariables;
  }

  /// Returns the names of enum constants handled by `caseTree`.
  static ImmutableSet<String> getHandledEnumValues(CaseTree caseTree) {
    return caseTree.getExpressions().stream()
        .map(ASTHelpers::getSymbol)
        .filter(Objects::nonNull)
        .map(symbol -> symbol.getSimpleName().toString())
        .collect(toImmutableSet());
  }

  /// Returns the names of enum constants handled across all `cases`.
  static ImmutableSet<String> getHandledEnumValues(List<? extends CaseTree> cases) {
    return cases.stream().flatMap(c -> getHandledEnumValues(c).stream()).collect(toImmutableSet());
  }

  /// Deletes the code that becomes dead once `replacedTree`, the statement at `state.getPath()`, is
  /// replaced by a statement that cannot complete normally: the statements after it in its
  /// statement list, and in turn those after each enclosing statement that can then no longer
  /// complete normally either. Returns `true` if successful, or `false` if the refactoring should
  /// be abandoned (in which case `suggestedFixBuilder` may hold some of the deletions and should be
  /// discarded).
  ///
  /// @param numberPulledUp the number of statements right after `replacedTree`, in its own
  ///   statement list, that move into the replacement and so are not deleted
  /// @param declineIfDeleted returns `true` for a statement whose deletion should instead abandon
  ///   the refactoring, for example because a separate finding may rewrite it with a fix that would
  ///   overlap the deletion
  static boolean deleteDeadCodeInAncestors(
      Tree replacedTree,
      VisitorState state,
      SuggestedFix.Builder suggestedFixBuilder,
      int numberPulledUp,
      Predicate<? super StatementTree> declineIfDeleted) {
    // `Reachability` sees only the original code, so the replacement is represented by the tree it
    // will be built from.  That tree is given to `Reachability` as a patch that cannot complete
    // normally, because the replacement cannot, but that is still analyzed inside, so that the
    // jumps it contains are recorded.  Statements that are to be deleted are not analyzed inside,
    // so that any jumps they contain are not recorded.  Every other statement is analyzed as
    // written, so that a jump that survives the fix (such as a `break` before the replaced tree,
    // which still exits an enclosing loop) is recorded.
    Set<Tree> deletedTrees = new HashSet<>();
    // Search up the AST for enclosing statement lists, marking any newly-dead code for deletion
    // along the way
    Tree childTree = state.getPath().getLeaf();
    for (TreePath path = state.getPath().getParentPath();
        path != null;
        path = path.getParentPath()) {
      Tree tree = path.getLeaf();
      List<? extends StatementTree> statements =
          getEnclosedStatements(tree).orElse(ImmutableList.of());
      int indexInStatements = statements.indexOf(childTree);
      if (indexInStatements >= 0) {
        ImmutableMap.Builder<Tree, CanCompleteNormallyPatch> patches = ImmutableMap.builder();
        patches.put(replacedTree, CANNOT_COMPLETE_NORMALLY_ANALYZE_INSIDE);
        deletedTrees.forEach(
            deletedTree -> patches.put(deletedTree, CANNOT_COMPLETE_NORMALLY_SKIP_INSIDE));
        boolean nextStatementReachable =
            Reachability.canCompleteNormally(
                statements.get(indexInStatements), patches.buildOrThrow());
        // Everything after this statement in this list (other than any pulled-up statements,
        // which move into the replacement) is about to be deleted, so accumulate it for the
        // ancestors' analyses.  Only deleted statements are patched this way: a statement that
        // survives must still be analyzed inside.
        int firstDeletedIndex = indexInStatements + 1 + numberPulledUp;
        List<? extends StatementTree> deletedStatements =
            statements.subList(firstDeletedIndex, statements.size());
        deletedTrees.addAll(deletedStatements);
        if (nextStatementReachable) {
          break;
        }
        // If a next statement in this statement list exists, then it is not reachable.
        if (!deletedStatements.isEmpty()) {
          if (deletedStatements.stream().anyMatch(declineIfDeleted)) {
            return false;
          }
          // A block is deleted up to and including its closing brace, which is then written
          // back.  A colon-style `case` has no block nor closing brace, so its dead statements
          // are deleted up to the last of them.
          int deletionEndPosition;
          String replacement;
          switch (tree) {
            case BlockTree blockTree -> {
              deletionEndPosition = state.getEndPosition(blockTree);
              replacement = "}";
            }
            case CaseTree caseTree -> {
              // A local variable declared in a colon-style `case` remains in scope in the later
              // case groups of the same switch block.  If any of them refers to it, then
              // deleting it would break them.  Nor can it be kept, because it is now
              // unreachable.  Decline to produce a finding instead
              if (isDeletedVariableReferencedLater(
                  path.getParentPath().getLeaf(), caseTree, deletedStatements)) {
                return false;
              }
              deletionEndPosition = state.getEndPosition(statements.getLast());
              replacement = "";
            }
            // Only a block or a colon-style `case` holds statements (see
            // `getEnclosedStatements`)
            default -> throw new AssertionError("Unexpected tree type: " + tree.getKind());
          }
          int deletionStartPosition = state.getEndPosition(statements.get(firstDeletedIndex - 1));
          String deletedRegion =
              state
                  .getSourceCode()
                  .subSequence(deletionStartPosition, deletionEndPosition)
                  .toString();
          // If the region we would delete looks interesting, bail out and just delete the
          // orphaned statements.
          if (deletedRegion.contains("LINT.")) {
            deletedStatements.forEach(suggestedFixBuilder::delete);
          } else {
            // If the region doesn't seem to contain interesting comments, delete it along with
            // comments: those comments are often just of the form "Unreachable code".
            suggestedFixBuilder.replace(deletionStartPosition, deletionEndPosition, replacement);
          }
        }
      }
      // Only applies in lowest statement list
      numberPulledUp = 0;
      childTree = tree;
    }
    return true;
  }

  /// Returns whether `tree` contains a switch statement or switch expression. A check that rewrites
  /// switches can pass this as the `declineIfDeleted` argument of [#deleteDeadCodeInAncestors]:
  /// deleting such a switch would overlap the fix of any separate finding that the check reports on
  /// it.
  static boolean hasSwitchInTree(Tree tree) {
    return Objects.equals(
        new TreeScanner<Boolean, Void>() {
          @Override
          public Boolean visitSwitch(SwitchTree switchTree, Void unused) {
            return true;
          }

          @Override
          public Boolean visitSwitchExpression(
              SwitchExpressionTree switchExpressionTree, Void unused) {
            return true;
          }

          @Override
          public Boolean reduce(@Nullable Boolean left, @Nullable Boolean right) {
            return Objects.equals(left, true) || Objects.equals(right, true);
          }
        }.scan(tree, null),
        true);
  }

  /// Returns the statements that `tree` holds directly, or empty if it holds none. Statements can
  /// only be held by a block or a colon-style `case`.
  private static Optional<List<? extends StatementTree>> getEnclosedStatements(Tree tree) {
    return switch (tree) {
      case BlockTree blockTree -> Optional.of(blockTree.getStatements());
      // Empty for an arrow-style `case`, whose body is a single statement rather than a list
      case CaseTree caseTree -> Optional.ofNullable(caseTree.getStatements());
      default -> Optional.empty();
    };
  }

  /// Returns the cases that follow `caseTree` in `switchTree`, its enclosing switch.
  private static List<? extends CaseTree> getSubsequentCases(Tree switchTree, CaseTree caseTree) {
    List<? extends CaseTree> cases =
        switch (switchTree) {
          case SwitchTree s -> s.getCases();
          case SwitchExpressionTree s -> s.getCases();
          default -> throw new IllegalArgumentException("not a switch: " + switchTree.getKind());
        };
    return cases.subList(cases.indexOf(caseTree) + 1, cases.size());
  }

  /// Returns whether a local variable declared by `deletedStatements`, which are deleted from
  /// `caseTree`, is referred to by a later case of `switchTree` (its enclosing `switch`).
  private static boolean isDeletedVariableReferencedLater(
      Tree switchTree, CaseTree caseTree, List<? extends StatementTree> deletedStatements) {
    ImmutableSet<Symbol> deletedVariableSymbols =
        deletedStatements.stream()
            .filter(VariableTree.class::isInstance)
            .map(s -> getSymbol((VariableTree) s))
            .collect(toImmutableSet());
    return !deletedVariableSymbols.isEmpty()
        && getSubsequentCases(switchTree, caseTree).stream()
            .anyMatch(laterCase ->
                !disjoint(getReferencedLocalVariablesInTree(laterCase), deletedVariableSymbols));
  }

  private SwitchUtils() {}
}
