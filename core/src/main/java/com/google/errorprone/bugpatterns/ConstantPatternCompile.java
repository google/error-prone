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

import static com.google.common.base.CaseFormat.LOWER_CAMEL;
import static com.google.common.base.CaseFormat.UPPER_UNDERSCORE;
import static com.google.common.collect.Iterables.getOnlyElement;
import static com.google.errorprone.BugPattern.SeverityLevel.WARNING;
import static com.google.errorprone.fixes.SuggestedFixes.renameVariableUsages;
import static com.google.errorprone.matchers.Description.NO_MATCH;
import static com.google.errorprone.matchers.RegexMatchers.PATTERN_COMPILE_METHODS;
import static com.google.errorprone.matchers.RegexMatchers.PATTERN_MATCHER_METHODS;
import static com.google.errorprone.matchers.RegexMatchers.PATTERN_QUOTE_METHODS;
import static com.google.errorprone.util.ASTHelpers.canBeRemoved;
import static com.google.errorprone.util.ASTHelpers.enclosingClass;
import static com.google.errorprone.util.ASTHelpers.getStartPosition;
import static com.google.errorprone.util.ASTHelpers.getSymbol;
import static com.google.errorprone.util.ASTHelpers.getType;
import static com.google.errorprone.util.ASTHelpers.isInStaticInitializer;
import static com.google.errorprone.util.ASTHelpers.isStatic;
import static java.lang.String.format;

import com.google.common.base.Ascii;
import com.google.common.collect.ImmutableList;
import com.google.errorprone.BugPattern;
import com.google.errorprone.VisitorState;
import com.google.errorprone.bugpatterns.BugChecker.ClassTreeMatcher;
import com.google.errorprone.fixes.SuggestedFix;
import com.google.errorprone.fixes.SuggestedFixes;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.MethodSymbol;
import com.sun.tools.javac.code.Symbol.VarSymbol;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import org.jspecify.annotations.Nullable;

/// Flags variables initialized with [java.util.regex.Pattern#compile(String)] calls that could be
/// constants.
///
/// @author bhagwani@google.com (Sumit Bhagwani)
@BugPattern(
    summary = "Variables initialized with Pattern#compile calls on constants can be constants",
    severity = WARNING)
public final class ConstantPatternCompile extends BugChecker implements ClassTreeMatcher {

  @Override
  public Description matchClass(ClassTree classTree, VisitorState state) {
    NameUniquifier nameUniquifier = new NameUniquifier();
    for (Tree member : classTree.getMembers()) {
      if (member instanceof VariableTree variableTree) {
        nameUniquifier.usedNames.add(variableTree.getName().toString());
      }
    }
    SuggestedFix.Builder fixBuilder = SuggestedFix.builder();
    Tree[] firstHit = new Tree[1];
    for (Tree member : classTree.getMembers()) {
      new SuppressibleTreePathScanner<Void, Void>(state) {
        @Override
        public Void visitClass(ClassTree node, Void unused) {
          // Don't descend into nested classes - we'll visit them later
          return null;
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
          Optional<SuggestedFix> fix =
              tryFix(tree, state.withPath(getCurrentPath()), nameUniquifier);
          if (fix.isPresent()) {
            fixBuilder.merge(fix.get());
            if (firstHit[0] == null) {
              firstHit[0] = tree;
            }
          }
          return super.visitMethodInvocation(tree, null);
        }

        private Optional<SuggestedFix> tryFix(
            MethodInvocationTree tree, VisitorState state, NameUniquifier nameUniquifier) {
          if (!PATTERN_COMPILE_METHODS.matches(tree, state)) {
            return Optional.empty();
          }
          if (!tree.getArguments().stream().allMatch(arg -> isArgStaticAndConstant(arg, state))) {
            return Optional.empty();
          }
          if (state.errorProneOptions().isTestOnlyTarget()) {
            return Optional.empty();
          }
          if (isInStaticInitializer(state)) {
            return Optional.empty();
          }
          Tree parent = state.getPath().getParentPath().getLeaf();
          if (parent instanceof VariableTree variableTree) {
            return handleVariable(variableTree, state, nameUniquifier);
          }
          return Optional.of(handleInlineExpression(tree, state, nameUniquifier));
        }
      }.scan(new TreePath(state.getPath(), member), null);
    }
    if (firstHit[0] == null) {
      return NO_MATCH;
    }
    return describeMatch(firstHit[0], fixBuilder.build());
  }

  private static SuggestedFix handleInlineExpression(
      MethodInvocationTree tree, VisitorState state, NameUniquifier nameUniquifier) {
    String nameSuggestion =
        nameUniquifier.uniquify(
            Optional.ofNullable(findNameFromMatcherArgument(state, state.getPath()))
                .orElse("PATTERN"));
    SuggestedFix.Builder fix = SuggestedFix.builder();
    return fix.replace(tree, nameSuggestion)
        .merge(
            SuggestedFixes.addMembers(
                state.findEnclosing(ClassTree.class),
                state,
                format(
                    "private static final %s %s = %s;",
                    SuggestedFixes.qualifyType(state, fix, getType(tree)),
                    nameSuggestion,
                    state.getSourceForNode(tree))))
        .build();
  }

  private static Optional<SuggestedFix> handleVariable(
      VariableTree tree, VisitorState state, NameUniquifier nameUniquifier) {
    MethodTree outerMethodTree = ASTHelpers.findEnclosingNode(state.getPath(), MethodTree.class);
    if (outerMethodTree == null) {
      return Optional.empty();
    }
    VarSymbol sym = getSymbol(tree);
    return switch (sym.getKind()) {
      case RESOURCE_VARIABLE -> Optional.of(SuggestedFix.emptyFix());
      case LOCAL_VARIABLE -> Optional.of(fixLocal(tree, outerMethodTree, state, nameUniquifier));
      default -> Optional.empty();
    };
  }

  private static SuggestedFix fixLocal(
      VariableTree tree,
      MethodTree outerMethodTree,
      VisitorState state,
      NameUniquifier nameUniquifier) {
    SuggestedFix fix = replaceRegexConstant(tree, state);
    if (!fix.isEmpty()) {
      return fix;
    }
    String rawName = inferName(tree, state);
    if (rawName == null) {
      return SuggestedFix.emptyFix();
    }
    String name = nameUniquifier.uniquify(rawName);
    MethodSymbol methodSymbol = getSymbol(outerMethodTree);
    boolean canUseStatic =
        enclosingClass(methodSymbol).getNestingKind() == NestingKind.TOP_LEVEL
            || outerMethodTree.getModifiers().getFlags().contains(Modifier.STATIC);
    String replacement =
        String.format(
            "private %s final %s %s = %s;",
            canUseStatic ? "static " : "",
            state.getSourceForNode(tree.getType()),
            name,
            state.getSourceForNode(tree.getInitializer()));
    return renameVariableUsages(tree, name, state).toBuilder()
        .postfixWith(outerMethodTree, replacement)
        .delete(tree)
        .build();
  }

  /// If the pattern variable is initialized with a regex from a `private static final String`
  /// constant, and the constant is only used once, store the `Pattern` in the existing constant.
  ///
  /// Before:
  ///
  /// ```
  /// private static final String MY_REGEX = "a+";
  /// ...
  /// Pattern p = Pattern.compile(MY_REGEX);
  /// p.matcher(...);
  /// ```
  ///
  /// After:
  ///
  /// ```
  /// private static final Pattern MY_REGEX = Pattern.compile("a+");
  /// ...
  /// MY_REGEX.matcher(...);
  /// ```
  private static SuggestedFix replaceRegexConstant(VariableTree tree, VisitorState state) {
    MethodInvocationTree initializer = (MethodInvocationTree) tree.getInitializer();
    ExpressionTree regex = initializer.getArguments().getFirst();
    Symbol regexSym = getSymbol(regex);
    if (regexSym == null
        || !regexSym.getKind().equals(ElementKind.FIELD)
        || !isStatic(regexSym)
        || !regexSym.getModifiers().contains(Modifier.FINAL)
        || !canBeRemoved((VarSymbol) regexSym)) {
      return SuggestedFix.emptyFix();
    }
    TreePath[] defPaths = {null};
    int[] uses = {0};
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitVariable(VariableTree tree, Void unused) {
        if (regexSym.equals(getSymbol(tree))) {
          defPaths[0] = getCurrentPath();
        }
        return super.visitVariable(tree, null);
      }

      @Override
      public Void visitIdentifier(IdentifierTree tree, Void unused) {
        if (regexSym.equals(getSymbol(tree))) {
          uses[0]++;
        }
        return super.visitIdentifier(tree, null);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
        if (regexSym.equals(getSymbol(tree))) {
          uses[0]++;
        }
        return super.visitMemberSelect(tree, null);
      }
    }.scan(state.getPath().getCompilationUnit(), null);
    if (uses[0] != 1) {
      return SuggestedFix.emptyFix();
    }
    TreePath defPath = defPaths[0];
    if (defPath == null) {
      return SuggestedFix.emptyFix();
    }
    VariableTree def = (VariableTree) defPath.getLeaf();
    if (def.getInitializer() == null) {
      return SuggestedFix.emptyFix();
    }
    List<? extends ExpressionTree> trailingArgs =
        initializer.getArguments().subList(1, initializer.getArguments().size());
    if (!trailingArgs.isEmpty()
        && (!(defPath.getParentPath().getLeaf() instanceof ClassTree defClass)
            || !defClass.equals(state.findEnclosing(ClassTree.class))
            || hasForwardFieldReference(trailingArgs, def, defClass))) {
      return SuggestedFix.emptyFix();
    }
    return SuggestedFix.builder()
        .replace(def.getType(), state.getSourceForNode(tree.getType()))
        .prefixWith(
            def.getInitializer(),
            state
                .getSourceCode()
                .subSequence(getStartPosition(initializer), getStartPosition(regex))
                .toString())
        .postfixWith(
            def.getInitializer(),
            state
                .getSourceCode()
                .subSequence(state.getEndPosition(regex), state.getEndPosition(initializer))
                .toString())
        .merge(renameVariableUsages(tree, def.getName().toString(), state))
        .delete(tree)
        .build();
  }

  private static boolean hasForwardFieldReference(
      List<? extends ExpressionTree> trailingArgs, VariableTree def, ClassTree defClass) {
    if (trailingArgs.isEmpty()) {
      return false;
    }
    Set<VarSymbol> laterFields = new HashSet<>();
    boolean seenDef = false;
    for (Tree member : defClass.getMembers()) {
      if (member.equals(def)) {
        seenDef = true;
      } else if (seenDef && member instanceof VariableTree field) {
        laterFields.add(getSymbol(field));
      }
    }
    if (laterFields.isEmpty()) {
      return false;
    }
    boolean[] hasForwardRef = {false};
    TreeScanner<Void, Void> scanner =
        new TreeScanner<Void, Void>() {
          @Override
          public Void visitIdentifier(IdentifierTree node, Void unused) {
            if (getSymbol(node) instanceof VarSymbol varSym && laterFields.contains(varSym)) {
              hasForwardRef[0] = true;
            }
            return super.visitIdentifier(node, null);
          }
        };
    for (ExpressionTree arg : trailingArgs) {
      scanner.scan(arg, null);
    }
    return hasForwardRef[0];
  }

  /// Infer a name when upgrading the `Pattern` local to a constant.
  private static @Nullable String inferName(VariableTree tree, VisitorState state) {
    String name;
    if ((name = fromName(tree)) != null) {
      return name;
    }
    if ((name = fromInitializer(tree, state)) != null) {
      return name;
    }
    if ((name = fromUse(tree, state)) != null) {
      return name;
    }
    return null;
  }

  /// Use the existing local variable's name, unless it's terrible.
  private static @Nullable String fromName(VariableTree tree) {
    String name = LOWER_CAMEL.to(UPPER_UNDERSCORE, tree.getName().toString());
    if (name.length() > 1 && !name.equals("PATTERN")) {
      return name;
    }
    return null;
  }

  /// If the pattern is initialized from an existing constant, re-use its name.
  ///
  /// e.g. use `FOO_PATTERN` for `Pattern.compile(FOO)` and `Pattern.compile(FOO_REGEX)`.
  private static @Nullable String fromInitializer(VariableTree tree, VisitorState state) {
    ExpressionTree regex = ((MethodInvocationTree) tree.getInitializer()).getArguments().getFirst();
    if (regex instanceof MethodInvocationTree methodInvocation
        && PATTERN_QUOTE_METHODS.matches(methodInvocation, state)
        && !methodInvocation.getArguments().isEmpty()) {
      regex = methodInvocation.getArguments().getFirst();
    }
    if (!(regex instanceof IdentifierTree identifierTree)) {
      return null;
    }
    String name = identifierTree.getName().toString();
    if (name.endsWith("_REGEX")) {
      name = name.substring(0, name.length() - "_REGEX".length());
    }
    if (name.endsWith("_PATTERN")) {
      // Give up if we have something like Pattern.compile(FOO_PATTERN),
      // we don't want to name the regex FOO_PATTERN_PATTERN.
      return null;
    }
    return name + "_PATTERN";
  }

  /// If the pattern is only used once in a call to `matcher`, and the argument is a variable, use
  /// that variable's name. For example, infer `FOO_PATTERN` from `pattern.matcher(foo)`. If the
  /// argument to the call is a method call, use the method's name.
  private static @Nullable String fromUse(VariableTree tree, VisitorState state) {
    VarSymbol sym = getSymbol(tree);
    ImmutableList.Builder<TreePath> usesBuilder = ImmutableList.builder();
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitIdentifier(IdentifierTree tree, Void unused) {
        if (sym.equals(getSymbol(tree))) {
          usesBuilder.add(getCurrentPath());
        }
        return null;
      }
    }.scan(state.getPath().getCompilationUnit(), null);
    ImmutableList<TreePath> uses = usesBuilder.build();
    if (uses.size() != 1) {
      return null;
    }
    TreePath use = getOnlyElement(uses);
    return findNameFromMatcherArgument(state, use);
  }

  /// If the path at `use` is a Pattern object whose .matcher method is being called on a variable
  /// CharSequence, returns the name of that variable.
  private static @Nullable String findNameFromMatcherArgument(VisitorState state, TreePath use) {
    Tree grandParent = use.getParentPath().getParentPath().getLeaf();
    if (!(grandParent instanceof ExpressionTree expressionTree)) {
      return null;
    }
    if (!PATTERN_MATCHER_METHODS.matches(expressionTree, state)) {
      return null;
    }
    ExpressionTree matchTree = ((MethodInvocationTree) grandParent).getArguments().getFirst();
    return switch (matchTree) {
      case IdentifierTree identifierTree ->
          convertToConstantName(identifierTree.getName().toString());
      case MethodInvocationTree methodInvocationTree ->
          convertToConstantName(getSymbol(methodInvocationTree).getSimpleName().toString());
      default -> null;
    };
  }

  private static String convertToConstantName(String variableName) {
    String root =
        variableName.equals(Ascii.toUpperCase(variableName))
            ? variableName
            : LOWER_CAMEL.to(UPPER_UNDERSCORE, variableName);
    return root + "_PATTERN";
  }

  private static boolean isArgStaticAndConstant(ExpressionTree arg, VisitorState state) {
    if (ASTHelpers.constValue(arg) != null) {
      return allReferencedVarsStatic(arg);
    }
    return switch (arg) {
      case ParenthesizedTree parenthesized ->
          isArgStaticAndConstant(parenthesized.getExpression(), state);
      case BinaryTree binary ->
          switch (binary.getKind()) {
            case PLUS, OR, AND, XOR ->
                isArgStaticAndConstant(binary.getLeftOperand(), state)
                    && isArgStaticAndConstant(binary.getRightOperand(), state);
            default -> false;
          };
      case MethodInvocationTree methodInvocation ->
          PATTERN_QUOTE_METHODS.matches(methodInvocation, state)
              && methodInvocation.getArguments().stream()
                  .allMatch(quoteArg -> isArgStaticAndConstant(quoteArg, state));
      default -> false;
    };
  }

  private static boolean allReferencedVarsStatic(Tree tree) {
    boolean[] result = {true};
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitIdentifier(IdentifierTree node, Void unused) {
        if (getSymbol(node) instanceof VarSymbol varSym && !isStatic(varSym)) {
          result[0] = false;
        }
        return super.visitIdentifier(node, null);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree node, Void unused) {
        if (getSymbol(node) instanceof VarSymbol varSym && !isStatic(varSym)) {
          result[0] = false;
        }
        return super.visitMemberSelect(node, null);
      }
    }.scan(tree, null);
    return result[0];
  }

  // TODO(b/250568455): Make this more widely available.
  private static final class NameUniquifier {
    final Set<String> usedNames = new HashSet<>();

    String uniquify(String name) {
      if (usedNames.add(name)) {
        return name;
      }
      int suffix = 2;
      while (!usedNames.add(name + suffix)) {
        suffix++;
      }
      return name + suffix;
    }
  }
}
