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

package com.google.errorprone.refaster;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static com.google.testing.compile.JavaFileObjects.forResource;
import static com.google.testing.compile.JavaFileObjects.forSourceLines;
import static org.junit.Assert.assertThrows;

import com.google.common.collect.ImmutableClassToInstanceMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.errorprone.CodeTransformer;
import com.google.errorprone.CompositeCodeTransformer;
import com.google.errorprone.SuppressionInfo;
import com.google.errorprone.SuppressionInfo.SuppressedState;
import com.google.errorprone.VisitorState;
import com.google.errorprone.fixes.ErrorProneEndPosTable;
import com.google.errorprone.fixes.Fix;
import com.google.errorprone.matchers.Description;
import com.google.errorprone.matchers.Matcher;
import com.google.errorprone.refaster.RefasterRuleIndex.RuleEntry;
import com.google.errorprone.refaster.Unifier.MatchContext;
import com.google.errorprone.util.ASTHelpers;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.EmptyStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree.Kind;
import com.sun.source.tree.TreeVisitor;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Symbol.ClassSymbol;
import com.sun.tools.javac.code.Symtab;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.JCTree.JCCompilationUnit;
import com.sun.tools.javac.tree.JCTree.JCExpression;
import com.sun.tools.javac.tree.JCTree.JCStatement;
import com.sun.tools.javac.tree.JCTree.JCVariableDecl;
import com.sun.tools.javac.tree.TreeMaker;
import com.sun.tools.javac.tree.TreeScanner;
import com.sun.tools.javac.util.Context;
import com.sun.tools.javac.util.Names;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import javax.tools.JavaFileObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/** Tests for {@link RefasterRuleIndex}. */
@RunWith(JUnit4.class)
public final class RefasterRuleIndexTest extends CompilerBasedTest {

  public static final class CountingMatcher implements Matcher<ExpressionTree> {
    static final AtomicInteger invocations = new AtomicInteger();
    static final AtomicInteger pathMismatches = new AtomicInteger();

    @Override
    public boolean matches(ExpressionTree tree, VisitorState state) {
      invocations.incrementAndGet();
      try {
        TreePath actual = state.getPath();
        TreePath expected = TreePath.getPath(actual.getCompilationUnit(), tree);
        if (!treePathsEqual(actual, expected)) {
          pathMismatches.incrementAndGet();
        }
      } catch (UnsupportedOperationException e) {
        pathMismatches.incrementAndGet();
      }
      return true;
    }

    private static boolean treePathsEqual(TreePath a, TreePath b) {
      while (a != null && b != null) {
        if (a.getLeaf() != b.getLeaf()) {
          return false;
        }
        a = a.getParentPath();
        b = b.getParentPath();
      }
      return a == null && b == null;
    }
  }

  public static final class ThrowingMatcher implements Matcher<ExpressionTree> {
    @Override
    public boolean matches(ExpressionTree tree, VisitorState state) {
      throw new IllegalStateException("intentional matcher failure");
    }
  }

  public static final class MethodInvocationOnlyMatcher implements Matcher<ExpressionTree> {
    @Override
    public boolean matches(ExpressionTree tree, VisitorState state) {
      return tree instanceof MethodInvocationTree;
    }
  }

  private record RecordedMatch(int ruleIndex, String checkName, int startPos, String fixSummary) {}

  private ImmutableList<RefasterRule<?, ?>> extractRules(JavaFileObject... templateFiles) {
    ImmutableList.Builder<RefasterRule<?, ?>> rules = ImmutableList.builder();
    for (JavaFileObject file : templateFiles) {
      List<JCCompilationUnit> units = new ArrayList<>();
      compile(
          new TreeScanner() {
            @Override
            public void visitTopLevel(JCCompilationUnit tree) {
              units.add(tree);
            }
          },
          file);
      for (JCCompilationUnit cu : units) {
        new com.sun.source.util.TreeScanner<Void, Void>() {
          @Override
          public Void visitClass(ClassTree classTree, Void unused) {
            for (CodeTransformer ct : RefasterRuleBuilderScanner.extractRules(classTree, context)) {
              collectRefasterRules(ct, rules);
            }
            return super.visitClass(classTree, null);
          }
        }.scan(cu, null);
      }
    }
    return rules.build();
  }

  private static void collectRefasterRules(
      CodeTransformer transformer, ImmutableList.Builder<RefasterRule<?, ?>> out) {
    if (transformer instanceof RefasterRule<?, ?> rule) {
      out.add(rule);
    } else if (transformer instanceof CompositeCodeTransformer composite) {
      for (CodeTransformer child : composite.transformers()) {
        collectRefasterRules(child, out);
      }
    }
  }

  private JCCompilationUnit compileSingleUnit(JavaFileObject source) {
    List<JCCompilationUnit> units = new ArrayList<>();
    compile(
        new TreeScanner() {
          @Override
          public void visitTopLevel(JCCompilationUnit tree) {
            units.add(tree);
          }
        },
        source);
    return Iterables.getOnlyElement(units);
  }

  private ImmutableList<RecordedMatch> assertIndexedMatchesBaseline(
      ImmutableList<RefasterRule<?, ?>> rules, JavaFileObject targetSource) {
    JCCompilationUnit cu = compileSingleUnit(targetSource);
    return assertIndexedMatchesBaseline(rules, cu, ImmutableList.of(new TreePath(cu)));
  }

  private ImmutableList<RecordedMatch> assertIndexedMatchesBaseline(
      ImmutableList<RefasterRule<?, ?>> rules, JCCompilationUnit cu, List<TreePath> paths) {
    assertThat(rules).isNotEmpty();

    List<RecordedMatch> baseline = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      int ruleIdx = i;
      RefasterRule<?, ?> rule = rules.get(i);
      for (TreePath path : paths) {
        rule.apply(path, context, d -> baseline.add(toRecordedMatch(ruleIdx, d, cu)));
      }
    }

    List<RuleEntry<Integer>> entries = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      entries.add(new RuleEntry<>(i, rules.get(i)));
    }
    RefasterRuleIndex<Integer> index = RefasterRuleIndex.create(entries);
    List<RecordedMatch> indexed = new ArrayList<>();
    index.applyAll(
        cu, paths, context, k -> true, (k, d) -> indexed.add(toRecordedMatch(k, d, cu)), null);
    indexed.sort(Comparator.comparingInt(RecordedMatch::ruleIndex));

    assertThat(indexed).containsExactlyElementsIn(baseline).inOrder();
    return ImmutableList.copyOf(indexed);
  }

  private static RecordedMatch toRecordedMatch(int ruleIndex, Description d, JCCompilationUnit cu) {
    String fixSummary =
        d.fixes.isEmpty()
            ? ""
            : d.fixes.getFirst().getReplacements(ErrorProneEndPosTable.create(cu)).toString();
    return new RecordedMatch(ruleIndex, d.checkName, d.position.getStartPosition(), fixSummary);
  }

  @Test
  public void expressionTemplates_parityAcrossKindsNegationAnyOfLiteralAndRepeated() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "Templates",
                """
                import com.google.errorprone.refaster.Refaster;
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.AlsoNegation;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.Repeated;
                import java.util.ArrayList;
                import java.util.List;
                public class Templates {
                  static class StringEqualsEmpty {
                    @BeforeTemplate boolean before(String s) { return s.equals(""); }
                    @AfterTemplate @AlsoNegation boolean after(String s) { return s.isEmpty(); }
                  }
                  static class AnyOfZeroLength {
                    @BeforeTemplate boolean before(String s) {
                      return Refaster.anyOf(s.length() == 0, s.equals(""));
                    }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                  static class NewArrayListZero {
                    @BeforeTemplate List<String> before() { return new ArrayList<String>(0); }
                    @AfterTemplate List<String> after() { return new ArrayList<String>(); }
                  }
                  static class FormatRepeated {
                    @BeforeTemplate String before(String fmt, @Repeated Object args) {
                      return String.format(fmt, Refaster.asVarargs(args));
                    }
                    @AfterTemplate String after(String fmt, @Repeated Object args) {
                      return fmt.formatted(Refaster.asVarargs(args));
                    }
                  }
                  static class UnusedTypeRule {
                    @BeforeTemplate int before(java.util.regex.Pattern p) { return p.flags(); }
                    @AfterTemplate int after(java.util.regex.Pattern p) { return 0; }
                  }
                  static class LongZeroCompare {
                    @BeforeTemplate boolean before(long x) { return x == 0; }
                    @AfterTemplate boolean after(long x) { return x == 0L; }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "Target",
            """
            import java.util.ArrayList;
            import java.util.List;
            public class Target {
              boolean f(String s, long n) {
                if ((s.equals(""))) return true;
                if (!s.equals("")) return false;
                if (s.length() == 0) return true;
                if (s.equals(/* comment */ "")) return false;
                List<String> l = new ArrayList<String>(0);
                String formatted = String.format("hello");
                return n == 0L && l.isEmpty() && formatted.isEmpty();
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    // Rules 0 and 1 (StringEqualsEmpty and its @AlsoNegation rule), 2 (AnyOfZeroLength),
    // 3 (NewArrayListZero), 4 (FormatRepeated), and 6 (LongZeroCompare) all match; rule 5
    // (UnusedTypeRule) has no matches.
    assertThat(ImmutableSet.copyOf(Iterables.transform(matches, RecordedMatch::ruleIndex)))
        .containsExactly(0, 1, 2, 3, 4, 6);
  }

  @Test
  public void blockTemplatesAndClassMembers_parity() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "BlockTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.List;
                public class BlockTemplates {
                  static class AddTwice {
                    @BeforeTemplate void before(List<String> list, String a, String b) {
                      list.add(a);
                      list.add(b);
                    }
                    @AfterTemplate void after(List<String> list, String a, String b) {
                      list.addAll(List.of(a, b));
                    }
                  }
                  static class RedundantIf {
                    @BeforeTemplate boolean before(boolean cond) {
                      if (cond) { return true; } else { return false; }
                    }
                    @AfterTemplate boolean after(boolean cond) {
                      return cond;
                    }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "BlockTarget",
            """
            import java.util.List;
            public class BlockTarget {
              boolean run(List<String> list, boolean c) {
                list.add("x");
                list.add("y");
                if (c) { return true; } else { return false; }
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex)).containsExactly(0, 1);
  }

  @Test
  public void suppressWarningsAndSubtreePaths_parity() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "SuppressedTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class SuppressedTemplates {
                  static class EqEmpty {
                    @BeforeTemplate boolean before(String s) { return s.equals(""); }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "SuppressedTarget",
            """
            public class SuppressedTarget {
              boolean unsuppressed(String s) { return s.equals(""); }
              @SuppressWarnings("EqEmpty")
              boolean methodSuppressed(String s) { return s.equals(""); }
              @SuppressWarnings("all")
              boolean allSuppressed(String s) { return s.equals(""); }
              @SuppressWarnings("unchecked")
              boolean otherSuppression(String s) { return s.equals(""); }
              boolean varSuppressed(String s) {
                @SuppressWarnings("EqEmpty")
                boolean b = s.equals("");
                return b || s.equals("");
              }
              @SuppressWarnings("EqEmpty")
              static class SuppressedInner {
                boolean inside(String s) { return s.equals(""); }
              }
            }
            """);

    // Full CU parity
    ImmutableList<RecordedMatch> fullMatches = assertIndexedMatchesBaseline(rules, target);
    assertThat(fullMatches).hasSize(3);

    // Subtree TreePath parity (verify ancestor @SuppressWarnings on SuppressedInner is respected!)
    JCCompilationUnit cu = compileSingleUnit(target);
    List<TreePath> methodPaths = new ArrayList<>();
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitMethod(MethodTree node, Void unused) {
        methodPaths.add(getCurrentPath());
        return super.visitMethod(node, null);
      }
    }.scan(cu, null);
    ImmutableList<RecordedMatch> subtreeMatches =
        assertIndexedMatchesBaseline(rules, cu, methodPaths);
    assertThat(subtreeMatches).hasSize(3);
  }

  @Test
  public void uMatches_skipsMatcherWhenParameterTypeIncompatible() {
    CountingMatcher.invocations.set(0);
    CountingMatcher.pathMismatches.set(0);
    RefasterRule<?, ?> rule =
        RefasterRule.create(
            "BigIntEq",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("java.math.BigInteger"),
                        "b", UClassType.create("java.math.BigInteger")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("b"))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    JavaFileObject target =
        forSourceLines(
            "MatcherTarget",
            """
            import java.math.BigInteger;
            public class MatcherTarget {
              boolean f(int x, int y, String s, String t, BigInteger b1, BigInteger b2) {
                return (x == y) || (s == t) || (b1 == b2);
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    RefasterRuleIndex<Integer> index =
        RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, rule)));

    List<Description> descriptions = new ArrayList<>();
    index.apply(new TreePath(cu), context, (k, d) -> descriptions.add(d));

    assertThat(descriptions).hasSize(1);
    // CountingMatcher must only run on (b1, b2), NOT on (x, y) or (s, t)!
    assertThat(CountingMatcher.invocations.get()).isEqualTo(2);
    assertThat(CountingMatcher.pathMismatches.get()).isEqualTo(0);
  }

  @Test
  public void errorHandler_isolatesCrashingRuleAndStopsAfterFirstFailure() {
    RefasterRule<?, ?> crashingRule =
        RefasterRule.create(
            "CrashingRule",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMatches.create(ThrowingMatcher.class, true, UFreeIdent.create("s")),
                    UClassType.create("java.lang.String")),
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UFreeIdent.create("s"),
                            "isEmpty",
                            UMethodType.create(UPrimitiveType.BOOLEAN))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    RefasterRule<?, ?> secondCrashingRule =
        RefasterRule.create(
            "SecondCrashingRule",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMatches.create(ThrowingMatcher.class, true, UFreeIdent.create("s")),
                    UClassType.create("java.lang.String"))),
            ImmutableList.of());
    ImmutableList<RefasterRule<?, ?>> goodRules =
        extractRules(
            forSourceLines(
                "GoodRule",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class GoodRule {
                  @BeforeTemplate boolean before(String s) { return s.equals(""); }
                  @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "ErrorIsolationTarget",
            """
            public class ErrorIsolationTarget {
              boolean f(String s, String t) { return s.equals("") && t.isEmpty(); }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    RefasterRuleIndex<String> index =
        RefasterRuleIndex.create(
            ImmutableList.of(
                new RuleEntry<>("crash", crashingRule),
                new RuleEntry<>("crash2", secondCrashingRule),
                new RuleEntry<>("good", goodRules.getFirst())));

    List<String> hitKeys = new ArrayList<>();
    List<String> failedKeys = new ArrayList<>();
    index.applyAll(
        cu,
        ImmutableList.of(new TreePath(cu)),
        context,
        k -> true,
        (k, d) -> hitKeys.add(k),
        (k, t) -> failedKeys.add(k));

    assertThat(failedKeys).containsExactly("crash", "crash2");
    assertThat(hitKeys).containsExactly("good");

    // When errorHandler is null, exceptions propagate immediately.
    ImmutableList<TreePath> paths = ImmutableList.of(new TreePath(cu));
    IllegalStateException thrown =
        assertThrows(
            IllegalStateException.class,
            () -> index.applyAll(cu, paths, context, k -> true, (k, d) -> {}, null));
    assertThat(thrown).hasMessageThat().contains("intentional matcher failure");
  }

  @Test
  public void entryFilter_filtersRulesByKey() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "FilterTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class FilterTemplates {
                  static class RuleA {
                    @BeforeTemplate boolean before(String s) { return s.equals(""); }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                  static class RuleB {
                    @BeforeTemplate int before(String s) { return s.length(); }
                    @AfterTemplate int after(String s) { return 0; }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "FilterTarget",
            """
            public class FilterTarget {
              boolean f(String s) { return s.equals("") && s.length() == 0; }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    RefasterRuleIndex<String> index =
        RefasterRuleIndex.create(
            ImmutableList.of(
                new RuleEntry<>("A", rules.get(0)), new RuleEntry<>("B", rules.get(1))));

    List<String> hitKeys = new ArrayList<>();
    index.applyAll(
        cu,
        ImmutableList.of(new TreePath(cu)),
        context,
        k -> k.equals("B"),
        (k, d) -> hitKeys.add(k),
        null);

    assertThat(hitKeys).containsExactly("B");
  }

  @Test
  public void entryFilter_mergedWildcardKindAndBlockDispatchAndTemplateOrder_matchesBaseline() {
    RefasterRule<?, ?> wildcardKeep =
        RefasterRule.create(
            "WildcardKeep",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMatches.create(
                        MethodInvocationOnlyMatcher.class, true, UFreeIdent.create("s")),
                    UClassType.create("java.lang.String"))),
            ImmutableList.of());
    RefasterRule<?, ?> wildcardDrop =
        RefasterRule.create(
            "WildcardDrop",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("n", UClassType.create("java.lang.Integer")),
                    UMatches.create(
                        MethodInvocationOnlyMatcher.class, true, UFreeIdent.create("n")),
                    UClassType.create("java.lang.Integer"))),
            ImmutableList.of());
    ImmutableList<RefasterRule<?, ?>> extractedRules =
        extractRules(
            forSourceLines(
                "MergedFilterTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.OfKind;
                import com.google.errorprone.refaster.annotation.Placeholder;
                import com.sun.source.tree.Tree.Kind;
                public class MergedFilterTemplates {
                  static class MethodInvWildcardKeep {
                    @BeforeTemplate String before(@OfKind(Kind.METHOD_INVOCATION) String s) {
                      return s;
                    }
                    @AfterTemplate String after(String s) { return s.strip(); }
                  }
                  static class MethodInvWildcardDrop {
                    @BeforeTemplate Integer before(@OfKind(Kind.METHOD_INVOCATION) Integer n) {
                      return n;
                    }
                    @AfterTemplate Integer after(Integer n) { return n + 1; }
                  }
                  static class NamedMethodKeep {
                    @BeforeTemplate boolean before(String s) { return s.equals(""); }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                  static class NamedMethodDrop {
                    @BeforeTemplate int before(String s) { return s.length(); }
                    @AfterTemplate int after(String s) { return 0; }
                  }
                  static class KindKeep {
                    @BeforeTemplate boolean before(int a, int b) { return a == b; }
                    @AfterTemplate boolean after(int a, int b) { return b == a; }
                  }
                  static class KindDrop {
                    @BeforeTemplate int before(int a, int b) { return a + b; }
                    @AfterTemplate int after(int a, int b) { return b + a; }
                  }
                  static class BlockKindKeep {
                    @BeforeTemplate boolean before(boolean c) {
                      if (c) {
                        return true;
                      }
                      return false;
                    }
                    @AfterTemplate boolean after(boolean c) { return c; }
                  }
                  static class BlockKindDrop {
                    @BeforeTemplate int before(int a) {
                      int x = a;
                      return x;
                    }
                    @AfterTemplate int after(int a) { return a; }
                  }
                  abstract static class BlockWildcardKeep {
                    @Placeholder abstract void setup(StringBuilder sb);
                    @BeforeTemplate void before(StringBuilder sb) {
                      setup(sb);
                      sb.setLength(0);
                    }
                    @AfterTemplate void after(StringBuilder sb) {
                      sb.setLength(0);
                    }
                  }
                  abstract static class BlockWildcardDrop {
                    @Placeholder abstract void setup(StringBuffer sb);
                    @BeforeTemplate void before(StringBuffer sb) {
                      setup(sb);
                      sb.setLength(0);
                    }
                    @AfterTemplate void after(StringBuffer sb) {
                      sb.setLength(0);
                    }
                  }
                }
                """));
    ImmutableList<RefasterRule<?, ?>> rules =
        ImmutableList.<RefasterRule<?, ?>>builder()
            .add(wildcardKeep, wildcardDrop)
            .addAll(extractedRules)
            .build();

    JavaFileObject target =
        forSourceLines(
            "MergedFilterTarget",
            """
            public class MergedFilterTarget {
              boolean exprs(String s, int a, int b, boolean c) {
                String trimmed = s.trim();
                Integer boxed = Integer.valueOf(a + b);
                int len = trimmed.length() + boxed;
                return trimmed.equals("") && (a == b) && (len == 0) && c;
              }
              boolean keepBlock(boolean c) {
                if (c) {
                  return true;
                }
                return false;
              }
              int dropBlock(int a) {
                int y = a;
                return y;
              }
              void blockWildcards(StringBuilder keepSb, StringBuffer dropSb) {
                keepSb.append("x");
                keepSb.setLength(0);
                dropSb.append("y");
                dropSb.setLength(0);
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    ImmutableList<TreePath> paths = ImmutableList.of(new TreePath(cu));
    List<RuleEntry<Integer>> entries = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      entries.add(new RuleEntry<>(i, rules.get(i)));
    }
    RefasterRuleIndex<Integer> index = RefasterRuleIndex.create(entries);

    // Keep only the even-indexed (*Keep) rules so every dispatch path (exprWildcard,
    // exprMethodInvWildcard, named method, kind bucket, block kind bucket, and blockWildcard) has
    // both active and filtered-out templates in the same scan.
    List<RecordedMatch> baseline = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      if (rules.get(i).qualifiedTemplateClass().endsWith("Keep")) {
        int ruleIdx = i;
        rules
            .get(i)
            .apply(paths.getFirst(), context, d -> baseline.add(toRecordedMatch(ruleIdx, d, cu)));
      }
    }

    List<RecordedMatch> indexed = new ArrayList<>();
    index.applyAll(
        cu,
        paths,
        context,
        k -> rules.get(k).qualifiedTemplateClass().endsWith("Keep"),
        (k, d) -> indexed.add(toRecordedMatch(k, d, cu)),
        null);
    indexed.sort(Comparator.comparingInt(RecordedMatch::ruleIndex));

    assertThat(indexed).containsExactlyElementsIn(baseline).inOrder();
    assertThat(ImmutableSet.copyOf(Iterables.transform(indexed, RecordedMatch::ruleIndex)))
        .containsExactly(0, 2, 4, 6, 8, 10);

    // Verify a single rule with two @BeforeTemplates in different buckets (template 0 in
    // exprWildcard, template 1 in exprMethodInvByName) delivers matches on the same AST node in
    // exact listener order matching RefasterRule.apply (pinning runSortedCandidates sorting).
    ImmutableMap<String, UType> strArg =
        ImmutableMap.of("s", UClassType.create("java.lang.String"));
    ExpressionTemplate wildcardBefore =
        ExpressionTemplate.create(
            strArg,
            UMatches.create(MethodInvocationOnlyMatcher.class, true, UFreeIdent.create("s")),
            UClassType.create("java.lang.String"));
    ExpressionTemplate namedBefore =
        ExpressionTemplate.create(
            strArg,
            UMethodInvocation.create(
                UMemberSelect.create(
                    UFreeIdent.create("s"),
                    "trim",
                    UMethodType.create(UClassType.create("java.lang.String")))),
            UClassType.create("java.lang.String"));
    ExpressionTemplate afterTemplate =
        ExpressionTemplate.create(
            strArg,
            UMethodInvocation.create(
                UMemberSelect.create(
                    UFreeIdent.create("s"),
                    "toUpperCase",
                    UMethodType.create(UClassType.create("java.lang.String")))),
            UClassType.create("java.lang.String"));
    RefasterRule<?, ?> multiBucketOrderRule =
        RefasterRule.create(
            "MultiBucketOrder",
            ImmutableList.of(wildcardBefore, namedBefore),
            ImmutableList.of(afterTemplate));
    JCCompilationUnit orderCu =
        compileSingleUnit(
            forSourceLines(
                "MultiBucketOrderTarget",
                """
                public class MultiBucketOrderTarget {
                  String f(String s) {
                    return s.trim();
                  }
                }
                """));
    List<RecordedMatch> orderBaseline = new ArrayList<>();
    multiBucketOrderRule.apply(
        new TreePath(orderCu), context, d -> orderBaseline.add(toRecordedMatch(0, d, orderCu)));
    List<RecordedMatch> orderIndexed = new ArrayList<>();
    RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, multiBucketOrderRule)))
        .apply(
            new TreePath(orderCu),
            context,
            (k, d) -> orderIndexed.add(toRecordedMatch(k, d, orderCu)));
    // Compare raw listener order without sorting: template 0 (wildcard -> s.trim().toUpperCase())
    // must fire before template 1 (named method -> s.toUpperCase()) at the shared `s.trim()` node.
    assertThat(orderIndexed).hasSize(2);
    assertThat(orderIndexed.get(0).fixSummary()).isNotEqualTo(orderIndexed.get(1).fixSummary());
    assertThat(orderIndexed).containsExactlyElementsIn(orderBaseline).inOrder();
  }

  @Test
  public void typeVariablesWithSameNameAndAnonymousClass_matchesEquivalently() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "TypeVarAnonTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Collection;
                public class TypeVarAnonTemplates {
                  static class CharSeqEmpty {
                    @BeforeTemplate boolean before(CharSequence cs) { return cs.length() == 0; }
                    @AfterTemplate boolean after(CharSequence cs) { return cs.isEmpty(); }
                  }
                  static class CollectionEmpty {
                    @BeforeTemplate boolean before(Collection<?> c) { return c.size() == 0; }
                    @AfterTemplate boolean after(Collection<?> c) { return c.isEmpty(); }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "TypeVarAnonTarget",
            """
            import java.util.ArrayList;
            import java.util.List;
            public class TypeVarAnonTarget {
              <T extends List<String>> int firstT(T a) { return a.hashCode(); }
              <T extends CharSequence> boolean secondT(T b) { return b.length() == 0; }
              boolean anon() {
                var x = new ArrayList<String>() {};
                return x.size() == 0;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex)).containsExactly(0, 1);
  }

  @Test
  public void blockTemplatesWithUIfAndEarlyReturn_matchesEquivalently() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "IfBlockTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class IfBlockTemplates {
                  static class IfElseReturn {
                    @BeforeTemplate
                    boolean before(boolean cond) {
                      if (cond) {
                        return true;
                      } else {
                        return false;
                      }
                    }
                    @AfterTemplate
                    boolean after(boolean cond) {
                      return cond;
                    }
                  }
                  static class VarThenIf {
                    @BeforeTemplate
                    int before(boolean cond, int a, int b) {
                      int x = a;
                      if (cond) {
                        x = b;
                      }
                      return x;
                    }
                    @AfterTemplate
                    int after(boolean cond, int a, int b) {
                      return cond ? b : a;
                    }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "IfBlockTarget",
            """
            public class IfBlockTarget {
              boolean earlyReturn(boolean c) {
                if (c) {
                  return true;
                }
                return false;
              }
              int varThenIf(boolean c, int a, int b) {
                int r = a;
                if (c) {
                  r = b;
                }
                return r;
              }
              int noIf(int a) {
                int r = a + 1;
                return r;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex)).containsExactly(0, 1);
  }

  @Test
  public void blockTemplateStartingWithPlaceholder_matchesEquivalently() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "LeadingPlaceholderTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.Placeholder;
                import java.util.List;
                public abstract class LeadingPlaceholderTemplate {
                  @Placeholder
                  abstract void setup(List<String> list);

                  @BeforeTemplate
                  void before(List<String> list) {
                    setup(list);
                    list.clear();
                  }

                  @AfterTemplate
                  void after(List<String> list) {
                    setup(list);
                    list.removeAll(list);
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "LeadingPlaceholderTarget",
            """
            import java.util.List;
            public class LeadingPlaceholderTarget {
              void run(List<String> list) {
                list.add("a");
                list.clear();
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(matches).hasSize(1);
  }

  @Test
  public void matchesAndOfKindWrappingAnyOfAndFreeIdent_matchesEquivalently() {
    UExpression stringIsEmpty =
        UMethodInvocation.create(
            UMemberSelect.create(
                UFreeIdent.create("s"), "isEmpty", UMethodType.create(UPrimitiveType.BOOLEAN)));
    RefasterRule<?, ?> matchesAnyOfRule =
        RefasterRule.create(
            "MatchesAnyOf",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "s", UClassType.create("java.lang.String"), "b", UPrimitiveType.BOOLEAN),
                    UMatches.create(
                        CountingMatcher.class,
                        true,
                        UAnyOf.create(stringIsEmpty, UFreeIdent.create("b"))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    UExpression stringLength =
        UMethodInvocation.create(
            UMemberSelect.create(
                UFreeIdent.create("s"), "length", UMethodType.create(UPrimitiveType.INT)));
    RefasterRule<?, ?> ofKindAnyOfRule =
        RefasterRule.create(
            "OfKindAnyOf",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "s", UClassType.create("java.lang.String"), "n", UPrimitiveType.INT),
                    UOfKind.create(
                        UAnyOf.create(stringLength, UFreeIdent.create("n")),
                        ImmutableSet.of(Kind.IDENTIFIER, Kind.METHOD_INVOCATION)),
                    UPrimitiveType.INT)),
            ImmutableList.of());

    // Target has neither java.lang.String nor isEmpty()/length(); both wrapped UAnyOf rules must
    // still match the primitive branch without being falsely pruned.
    JavaFileObject primitiveOnlyTarget =
        forSourceLines(
            "PrimitiveOnlyTarget",
            """
            public class PrimitiveOnlyTarget {
              boolean check(boolean flag) { return flag; }
              int count(int value) { return value; }
            }
            """);

    ImmutableList<RecordedMatch> primitiveMatches =
        assertIndexedMatchesBaseline(
            ImmutableList.of(matchesAnyOfRule, ofKindAnyOfRule), primitiveOnlyTarget);
    assertThat(Iterables.transform(primitiveMatches, RecordedMatch::checkName))
        .containsAtLeast("MatchesAnyOf", "OfKindAnyOf");

    // Also verify @OfKind wrapping a UFreeIdent receiver in a compiled template.
    ImmutableList<RefasterRule<?, ?>> ofKindReceiverRules =
        extractRules(
            forSourceLines(
                "OfKindReceiverTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.OfKind;
                import com.sun.source.tree.Tree.Kind;
                public class OfKindReceiverTemplate {
                  @BeforeTemplate
                  boolean before(@OfKind(Kind.IDENTIFIER) String s) {
                    return s.length() == 0;
                  }
                  @AfterTemplate
                  boolean after(String s) {
                    return s.isEmpty();
                  }
                }
                """));
    JavaFileObject receiverTarget =
        forSourceLines(
            "OfKindReceiverTarget",
            """
            public class OfKindReceiverTarget {
              boolean f(String s) { return s.length() == 0 && s.trim().length() == 0; }
            }
            """);

    assertThat(assertIndexedMatchesBaseline(ofKindReceiverRules, receiverTarget)).hasSize(1);
  }

  @Test
  public void arrayTypesSatisfyingSerializableAndCloneable_matchesEquivalently() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "ArraySupertypesTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.io.Serializable;
                import java.util.Objects;
                public class ArraySupertypesTemplates {
                  static class SerializableNonNull {
                    @BeforeTemplate
                    Serializable before(Serializable s) {
                      return Objects.requireNonNull(s);
                    }
                    @AfterTemplate
                    Serializable after(Serializable s) {
                      return s;
                    }
                  }
                  static class CloneableNonNull {
                    @BeforeTemplate
                    Cloneable before(Cloneable c) {
                      return Objects.requireNonNull(c);
                    }
                    @AfterTemplate
                    Cloneable after(Cloneable c) {
                      return c;
                    }
                  }
                }
                """));

    // No null literals and no explicit Serializable/Cloneable mentions; only int[] satisfies both.
    JavaFileObject target =
        forSourceLines(
            "ArraySupertypesTarget",
            """
            import java.util.Objects;
            public class ArraySupertypesTarget {
              int[] check(int[] values) {
                return Objects.requireNonNull(values);
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex)).containsExactly(0, 1);
  }

  private ImmutableClassToInstanceMap<Annotation> extractNoAutoboxingAnnotations() {
    ImmutableList<RefasterRule<?, ?>> extracted =
        extractRules(
            forSourceLines(
                "NoAutoboxingHolder",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import com.google.errorprone.refaster.annotation.NoAutoboxing;
                public class NoAutoboxingHolder {
                  @BeforeTemplate
                  @NoAutoboxing
                  Integer before(Integer a) {
                    return a;
                  }
                  @AfterTemplate
                  Integer after(Integer a) {
                    return a;
                  }
                }
                """));
    return extracted.getFirst().beforeTemplates().getFirst().annotations();
  }

  @Test
  public void suppressAllProbe_matchesOnlySuppressWarningsAll() {
    JavaFileObject target =
        forSourceLines(
            "ProbeTarget",
            """
            public class ProbeTarget {
              @SuppressWarnings("all")
              void suppressedAll() {}

              @SuppressWarnings("unchecked")
              void suppressedOther() {}

              void unsuppressed() {}
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    VisitorState state = VisitorState.createForUtilityPurposes(context);
    Map<String, SuppressedState> statesByMethod = new HashMap<>();
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitMethod(MethodTree node, Void unused) {
        Symbol sym = ASTHelpers.getDeclaredSymbol(node);
        if (sym != null && !node.getName().contentEquals("<init>")) {
          SuppressionInfo info =
              SuppressionInfo.EMPTY.withExtendedSuppressions(sym, state, ImmutableSet.of());
          statesByMethod.put(
              node.getName().toString(),
              info.suppressedState(
                  RefasterSuppressionHelper.SUPPRESS_ALL_PROBE,
                  /* suppressedInGeneratedCode= */ false,
                  state));
        }
        return super.visitMethod(node, null);
      }
    }.scan(cu, null);

    assertThat(statesByMethod)
        .containsExactly(
            "suppressedAll", SuppressedState.SUPPRESSED,
            "suppressedOther", SuppressedState.UNSUPPRESSED,
            "unsuppressed", SuppressedState.UNSUPPRESSED);
  }

  @Test
  public void preFilter_skipsTemplateWhenRequiredTypeAbsent() {
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> rule =
        RefasterRule.create(
            "StringAndPattern",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "s", UClassType.create("java.lang.String"),
                        "p", UClassType.create("java.util.regex.Pattern")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s")),
                        UFreeIdent.create("p")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    JavaFileObject target =
        forSourceLines(
            "NoPatternTarget",
            """
            public class NoPatternTarget {
              boolean f(String s, Object o) {
                return s == o;
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    RefasterRuleIndex<Integer> index =
        RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, rule)));
    List<Description> descriptions = new ArrayList<>();
    index.apply(new TreePath(cu), context, (k, d) -> descriptions.add(d));

    assertThat(descriptions).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(0);
  }

  @Test
  public void preFilter_skipsTemplateWhenRequiredMethodNameAbsent() {
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> rule =
        RefasterRule.create(
            "FlagAndEndsWith",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "flag", UPrimitiveType.BOOLEAN, "s", UClassType.create("java.lang.String")),
                    UBinary.create(
                        Kind.CONDITIONAL_AND,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("flag")),
                        UMethodInvocation.create(
                            UMemberSelect.create(
                                UFreeIdent.create("s"),
                                "endsWith",
                                UMethodType.create(
                                    UPrimitiveType.BOOLEAN, UClassType.create("java.lang.String"))),
                            UFreeIdent.create("s"))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    // Target has boolean and java.lang.String, so class requirements pass, but never calls
    // endsWith(), so the method-name pre-filter must skip the template before CountingMatcher runs.
    JavaFileObject target =
        forSourceLines(
            "NoEndsWithTarget",
            """
            public class NoEndsWithTarget {
              boolean f(boolean flag, String s) {
                return flag && s.isEmpty();
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    RefasterRuleIndex<Integer> index =
        RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, rule)));
    List<Description> descriptions = new ArrayList<>();
    index.apply(new TreePath(cu), context, (k, d) -> descriptions.add(d));

    assertThat(descriptions).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(0);
  }

  @Test
  public void uMatches_respectsNoAutoboxingAndAllowsAutoboxingOnPrimitives() {
    ImmutableClassToInstanceMap<Annotation> noAutoboxingAnnotations =
        extractNoAutoboxingAnnotations();
    JavaFileObject target =
        forSourceLines(
            "AutoboxingTarget",
            """
            public class AutoboxingTarget {
              boolean f(int x, Integer y) {
                return x == y;
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    ImmutableMap<String, UType> argTypes =
        ImmutableMap.of(
            "a", UClassType.create("java.lang.Integer"),
            "b", UClassType.create("java.lang.Integer"));
    UExpression expr =
        UBinary.create(
            Kind.EQUAL_TO,
            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
            UFreeIdent.create("b"));

    // With @NoAutoboxing: primitive `x` is rejected before invoking CountingMatcher.
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> noAutoboxingRule =
        RefasterRule.create(
            "NoAutoboxingIntEq",
            ImmutableList.of(
                ExpressionTemplate.create(
                    noAutoboxingAnnotations,
                    ImmutableList.of(),
                    argTypes,
                    expr,
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    List<Description> noAutoboxDescriptions = new ArrayList<>();
    RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, noAutoboxingRule)))
        .apply(new TreePath(cu), context, (k, d) -> noAutoboxDescriptions.add(d));
    assertThat(noAutoboxDescriptions).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(0);

    // Without @NoAutoboxing: primitive `x` boxes to Integer, invokes CountingMatcher, and matches.
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> autoboxingRule =
        RefasterRule.create(
            "AutoboxingIntEq",
            ImmutableList.of(ExpressionTemplate.create(argTypes, expr, UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    List<Description> autoboxDescriptions = new ArrayList<>();
    RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, autoboxingRule)))
        .apply(new TreePath(cu), context, (k, d) -> autoboxDescriptions.add(d));
    assertThat(autoboxDescriptions).hasSize(1);
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);
  }

  @Test
  public void primitiveBoxing_suppliesBoxedClassRequirementWhenTargetHasOnlyPrimitives() {
    RefasterRule<?, ?> autoboxingRule =
        RefasterRule.create(
            "AutoboxingIntEq",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("java.lang.Integer"),
                        "b", UClassType.create("java.lang.Integer")),
                    UBinary.create(Kind.EQUAL_TO, UFreeIdent.create("a"), UFreeIdent.create("b")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    // Target mentions only primitive `int` (never `Integer`), pinning boxed-class collection in
    // collectAstSignature.
    JavaFileObject primitiveOnlyTarget =
        forSourceLines(
            "PrimitiveOnlyIntEqTarget",
            """
            public class PrimitiveOnlyIntEqTarget {
              boolean f(int x, int y) {
                return x == y;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches =
        assertIndexedMatchesBaseline(ImmutableList.of(autoboxingRule), primitiveOnlyTarget);
    assertThat(matches).hasSize(1);
  }

  @Test
  public void placeholderVerificationVisitor_skipsEarlyTypeCheckInCouldUnify() {
    compile(
        forSourceLines(
            "PlaceholderProbeTarget",
            """
            public class PlaceholderProbeTarget {
              int f(int x) {
                return x;
              }
            }
            """));
    JCCompilationUnit cu = Iterables.getOnlyElement(compilationUnits);
    MethodTree methodF = getMethodDeclaration("f");
    Unifier unifier =
        new Unifier(context, cu, ImmutableMap.of("s", UClassType.create("java.lang.String")), true);
    UExpression matchesString =
        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s"));
    PlaceholderVerificationVisitor visitor =
        new PlaceholderVerificationVisitor(
            ImmutableList.of(matchesString), ImmutableList.of(matchesString));

    CountingMatcher.invocations.set(0);
    Boolean verified = visitor.scan(methodF.getBody(), unifier);
    assertThat(verified).isTrue();
    assertThat(visitor.allRequiredMatched()).isTrue();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);
  }

  @Test
  public void uMatches_allowsNullNonClassExpectedTypeAndUnattributedExpressions() {
    // 1. Null literal (TypeTag.BOT) matches UClassType parameter.
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> nullRule =
        RefasterRule.create(
            "NullBigIntEq",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("java.math.BigInteger"),
                        "b", UClassType.create("java.math.BigInteger")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
                        UFreeIdent.create("b")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    JCCompilationUnit nullCu =
        compileSingleUnit(
            forSourceLines(
                "NullTarget",
                """
                import java.math.BigInteger;
                public class NullTarget {
                  boolean f(BigInteger b) {
                    return null == b;
                  }
                }
                """));
    List<Description> nullDescriptions = new ArrayList<>();
    RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, nullRule)))
        .apply(new TreePath(nullCu), context, (k, d) -> nullDescriptions.add(d));
    assertThat(nullDescriptions).hasSize(1);
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);

    // 2. Non-UClassType expected parameter (UPrimitiveType.INT).
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> primitiveRule =
        RefasterRule.create(
            "IntPlusOne",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("a", UPrimitiveType.INT),
                    UBinary.create(
                        Kind.PLUS,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
                        ULiteral.intLit(1)),
                    UPrimitiveType.INT)),
            ImmutableList.of());
    JCCompilationUnit intCu =
        compileSingleUnit(
            forSourceLines(
                "IntTarget",
                """
                public class IntTarget {
                  int f(int x) {
                    return x + 1;
                  }
                }
                """));
    List<Description> intDescriptions = new ArrayList<>();
    RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, primitiveRule)))
        .apply(new TreePath(intCu), context, (k, d) -> intDescriptions.add(d));
    assertThat(intDescriptions).hasSize(1);
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);

    // 3. Unattributed JCExpression (type == null) does not throw and is not rejected.
    CountingMatcher.invocations.set(0);
    TreeMaker maker = TreeMaker.instance(context);
    JCExpression unattributed = maker.Binary(JCTree.Tag.PLUS, maker.Literal(1), maker.Literal(2));
    assertThat(unattributed.type).isNull();
    Unifier unifier =
        new Unifier(
            context, intCu, ImmutableMap.of("a", UClassType.create("java.lang.Integer")), true);
    assertThat(
            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a"))
                .unify(unattributed, unifier)
                .findFirst())
        .isPresent();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);
  }

  @Test
  public void uMatches_standaloneRefasterRuleApplyResolvesKnownAndUnknownClasses() {
    JCCompilationUnit cu =
        compileSingleUnit(
            forSourceLines(
                "StandaloneTarget",
                """
                import java.math.BigInteger;
                public class StandaloneTarget {
                  boolean f(String s, String t, BigInteger b1, BigInteger b2) {
                    return (s == t) || (b1 == b2);
                  }
                }
                """));

    // Known class resolved via Unifier without MatchContext.
    CountingMatcher.invocations.set(0);
    CountingMatcher.pathMismatches.set(0);
    RefasterRule<?, ?> knownRule =
        RefasterRule.create(
            "StandaloneBigInt",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("java.math.BigInteger"),
                        "b", UClassType.create("java.math.BigInteger")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("b"))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    List<Description> knownMatches = new ArrayList<>();
    knownRule.apply(new TreePath(cu), context, knownMatches::add);
    assertThat(knownMatches).hasSize(1);
    assertThat(CountingMatcher.invocations.get()).isEqualTo(2);
    assertThat(CountingMatcher.pathMismatches.get()).isEqualTo(0);

    // Unknown class returns null via Unifier without MatchContext and skips CountingMatcher.
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> unknownRule =
        RefasterRule.create(
            "StandaloneUnknown",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("com.example.NonExistentType"),
                        "b", UClassType.create("com.example.NonExistentType")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("a")),
                        UFreeIdent.create("b")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    List<Description> unknownMatches = new ArrayList<>();
    unknownRule.apply(new TreePath(cu), context, unknownMatches::add);
    assertThat(unknownMatches).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(0);

    // Invalid class name that resolves to javac's Symtab.errSymbol (a ClassSymbol) returns null.
    assertThat(new Unifier(context, cu).resolveClassOrNull("")).isNull();
  }

  @Test
  public void uMatches_plainPathSubtypeGenericAndRepeatedPrimitiveVarargs_matchesEquivalently() {
    RefasterRule<?, ?> subtypeArgRule =
        RefasterRule.create(
            "SubtypeArg",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("cs", UClassType.create("java.lang.CharSequence")),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("cs")),
                            "length",
                            UMethodType.create(UPrimitiveType.INT))),
                    UPrimitiveType.INT)),
            ImmutableList.of());
    RefasterRule<?, ?> genericClassRule =
        RefasterRule.create(
            "GenericClassParam",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "list",
                        UClassType.create("java.util.List", UClassType.create("java.lang.String"))),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("list")),
                            "isEmpty",
                            UMethodType.create(UPrimitiveType.BOOLEAN))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    UTypeVar tVar = UTypeVar.create("T", UClassType.create("java.lang.Number"));
    RefasterRule<?, ?> typeVarRule =
        RefasterRule.create(
            "TypeVarParam",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableClassToInstanceMap.of(),
                    ImmutableList.of(tVar),
                    ImmutableMap.of("n", tVar),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("n")),
                            "toString",
                            UMethodType.create(UClassType.create("java.lang.String")))),
                    UClassType.create("java.lang.String"))),
            ImmutableList.of());
    RefasterRule<?, ?> repeatedVarargsRule =
        RefasterRule.create(
            "RepeatedPrimitiveVarargs",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "fmt", UClassType.create("java.lang.String"),
                        "args", UClassType.create("java.lang.String")),
                    UMethodInvocation.create(
                        UStaticIdent.create(
                            "java.lang.String",
                            "format",
                            UMethodType.create(
                                UClassType.create("java.lang.String"),
                                UClassType.create("java.lang.String"),
                                UArrayType.create(UClassType.create("java.lang.Object")))),
                        UFreeIdent.create("fmt"),
                        URepeated.create(
                            "args",
                            UMatches.create(
                                CountingMatcher.class, true, UFreeIdent.create("args")))),
                    UClassType.create("java.lang.String"))),
            ImmutableList.of());
    ImmutableList<RefasterRule<?, ?>> rules =
        ImmutableList.of(subtypeArgRule, genericClassRule, typeVarRule, repeatedVarargsRule);

    JavaFileObject target =
        forSourceLines(
            "UMatchesPlainPathTarget",
            """
            import java.util.ArrayList;
            import java.util.List;
            public class UMatchesPlainPathTarget {
              int subtype(String s) {
                return s.length();
              }
              boolean genericParams(ArrayList<String> strings, List<Integer> ints, String s) {
                return strings.isEmpty() && ints.isEmpty() && s.isEmpty();
              }
              String typeVar(Integer n, String s) {
                return n.toString() + s.toString();
              }
              String repeated(Object extra, Integer boxed) {
                return String.format("%d-%d", 1, 2)
                    + String.format("%d-%s", 1, extra)
                    + String.format("%s", boxed);
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    // Rule 0 (SubtypeArg): s.length()
    // Rule 1 (GenericClassParam): strings.isEmpty() (ints.isEmpty() fails typecheck, s.isEmpty()
    // skipped)
    // Rule 2 (TypeVarParam): n.toString() (s.toString() fails bound)
    // Rule 3 (RepeatedPrimitiveVarargs): (1, 2) and (1, extra) match via Types.lub returning error
    // type on primitives; (boxed) does not match.
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex))
        .containsExactly(0, 1, 2, 3, 3);

    // Also verify directly on the plain path that GenericClassParam skips CountingMatcher on
    // non-List `s.isEmpty()`.
    JCCompilationUnit skipCu =
        compileSingleUnit(
            forSourceLines(
                "GenericSkipTarget",
                """
                public class GenericSkipTarget {
                  boolean f(String s) {
                    return s.isEmpty();
                  }
                }
                """));
    CountingMatcher.invocations.set(0);
    List<Description> skipMatches = new ArrayList<>();
    genericClassRule.apply(new TreePath(skipCu), context, skipMatches::add);
    assertThat(skipMatches).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(0);

    // Second occurrence of an already-bound @Matches parameter with a poly expression typed wider
    // on the second parameter: UFreeIdent matches by source text and only the first binding is
    // type-checked, so UMatches must skip its early type check once bound.
    RefasterRule<?, ?> secondOccurrenceRule =
        RefasterRule.create(
            "SecondOccurrencePoly",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.Runnable")),
                    UMethodInvocation.create(
                        UStaticIdent.create(
                            "PolyTarget",
                            "take",
                            UMethodType.create(
                                UPrimitiveType.BOOLEAN,
                                UClassType.create("java.lang.Runnable"),
                                UClassType.create("java.lang.Object"))),
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s")),
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s"))),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    JavaFileObject polyTarget =
        forSourceLines(
            "PolyTarget",
            """
            public class PolyTarget {
              static boolean take(Runnable r, Object o) {
                return r == o;
              }
              static <T> T make() {
                return null;
              }
              boolean f() {
                return take(make(), make());
              }
            }
            """);
    assertThat(assertIndexedMatchesBaseline(ImmutableList.of(secondOccurrenceRule), polyTarget))
        .hasSize(1);
  }

  @Test
  public void nullLiteralBindsClassTypedFreeVar_whenTargetNeverMentionsClass() {
    RefasterRule<?, ?> nullRule =
        RefasterRule.create(
            "NullBigIntEq",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "a", UClassType.create("java.math.BigInteger"),
                        "b", UClassType.create("java.math.BigInteger")),
                    UBinary.create(Kind.EQUAL_TO, UFreeIdent.create("a"), UFreeIdent.create("b")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    // Target never imports or mentions BigInteger; hasNullOrErrorType must prevent class-based
    // argument pre-filtering from pruning the rule.
    JavaFileObject target =
        forSourceLines(
            "NullOnlyTarget",
            """
            public class NullOnlyTarget {
              boolean f() {
                return null == null;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches =
        assertIndexedMatchesBaseline(ImmutableList.of(nullRule), target);
    assertThat(matches).hasSize(1);
  }

  @Test
  public void uMatches_treePathMatchesFullAncestorChainAcrossScopes() {
    RefasterRule<?, ?> eqEmptyRule =
        RefasterRule.create(
            "EqEmpty",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s")),
                            "equals",
                            UMethodType.create(
                                UPrimitiveType.BOOLEAN, UClassType.create("java.lang.Object"))),
                        ULiteral.stringLit("")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());
    RefasterRule<?, ?> trimRule =
        RefasterRule.create(
            "TrimStr",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of("s", UClassType.create("java.lang.String")),
                    UMethodInvocation.create(
                        UMemberSelect.create(
                            UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s")),
                            "trim",
                            UMethodType.create(UClassType.create("java.lang.String")))),
                    UClassType.create("java.lang.String"))),
            ImmutableList.of());
    ImmutableList<RefasterRule<?, ?>> rules = ImmutableList.of(eqEmptyRule, trimRule);

    JavaFileObject target =
        forSourceLines(
            "TreePathScopesTarget",
            """
            import java.util.function.Predicate;
            public class TreePathScopesTarget {
              private final boolean fieldInit = "field".equals("");

              boolean run(String s) {
                boolean inMethod = s.equals("");
                Predicate<String> inLambda = x -> x.equals("");
                if ((s.equals(""))) {
                  return fieldInit;
                }
                while ((s.equals(""))) {
                  break;
                }
                do {
                  break;
                } while ((s.equals("")));
                synchronized ((s.trim())) {
                  return inMethod && inLambda.test(s);
                }
              }
            }
            """);

    JCCompilationUnit cu = compileSingleUnit(target);
    ImmutableList<RuleEntry<Integer>> entries =
        ImmutableList.of(new RuleEntry<>(0, rules.get(0)), new RuleEntry<>(1, rules.get(1)));
    RefasterRuleIndex<Integer> index = RefasterRuleIndex.create(entries);

    // Run indexed scanner alone with fresh counters so pathMismatches strictly verifies the
    // indexed scanner's manually maintained TreePath across field, method, lambda, and parens.
    CountingMatcher.invocations.set(0);
    CountingMatcher.pathMismatches.set(0);
    List<RecordedMatch> indexed = new ArrayList<>();
    index.apply(new TreePath(cu), context, (k, d) -> indexed.add(toRecordedMatch(k, d, cu)));
    assertThat(indexed).hasSize(7);
    assertThat(CountingMatcher.invocations.get()).isEqualTo(7);
    assertThat(CountingMatcher.pathMismatches.get()).isEqualTo(0);

    ImmutableList<RecordedMatch> parity =
        assertIndexedMatchesBaseline(rules, cu, ImmutableList.of(new TreePath(cu)));
    assertThat(parity).hasSize(7);
  }

  @Test
  public void blockTemplate_matchWithMatchContextOnNonBlockReturnsEmpty() {
    JCCompilationUnit cu =
        compileSingleUnit(
            forSourceLines(
                "NonBlockTarget",
                """
                public class NonBlockTarget {}
                """));
    BlockTemplate template = BlockTemplate.create(UReturn.create(ULiteral.intLit(0)));
    Unifier.MatchContext matchContext = new Unifier.MatchContext(context, cu);
    assertThat(template.match(cu, matchContext, new TreePath(cu))).isEmpty();
  }

  @Test
  public void fieldAccessAndLoopStatements_parity() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "FieldAndLoopTemplates",
                """
                import com.google.errorprone.refaster.Refaster;
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.io.StreamTokenizer;
                public class FieldAndLoopTemplates {
                  static class EqEmpty {
                    @BeforeTemplate boolean before(String s) { return s.equals(""); }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                  static class TokenizerTtype {
                    @BeforeTemplate int before(StreamTokenizer st) { return st.ttype; }
                    @AfterTemplate int after(StreamTokenizer st) { return st.ttype + 0; }
                  }
                  static class AnyOfEmpty {
                    @BeforeTemplate boolean before(String s) {
                      return Refaster.anyOf(s.equals(""), s.isEmpty());
                    }
                    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                  }
                  static class AnyOfTrim {
                    @BeforeTemplate String before(String s) {
                      return Refaster.anyOf(s.trim(), s.strip());
                    }
                    @AfterTemplate String after(String s) { return s; }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "FieldAndLoopTarget",
            """
            import java.io.Reader;
            import java.io.StreamTokenizer;
            public class FieldAndLoopTarget extends StreamTokenizer {
              FieldAndLoopTarget(Reader r) {
                super(r);
              }

              int run(String s, StreamTokenizer st) {
                while ((s.equals(""))) {
                  if ((s.equals(""))) {
                    break;
                  }
                }
                do {
                  if (s.equals("")) {
                    break;
                  }
                } while ((s.equals("")));
                synchronized ((s.trim())) {
                  if (s.equals("")) {
                    return st.ttype;
                  }
                }
                return ttype;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(matches).hasSize(13);
  }

  @Test
  public void explicitMethodTypeArgumentInBeforeTemplate_matchesEquivalently() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "ExplicitTypeArgTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.Collections;
                public class ExplicitTypeArgTemplate {
                  @BeforeTemplate
                  int before() {
                    return Collections.<Thread>emptyList().size();
                  }
                  @AfterTemplate
                  int after() {
                    return 0;
                  }
                }
                """));

    // Target never mentions java.lang.Thread; UMethodInvocation does not unify type arguments,
    // so both baseline and index must still match.
    JavaFileObject target =
        forSourceLines(
            "ExplicitTypeArgTarget",
            """
            import java.util.Collections;
            public class ExplicitTypeArgTarget {
              int f() {
                return Collections.emptyList().size();
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(matches).hasSize(1);
  }

  @Test
  public void incompleteTypeClosure_failsOpenWithoutPruningClassRequirements() {
    CountingMatcher.invocations.set(0);
    RefasterRule<?, ?> rule =
        RefasterRule.create(
            "StringAndPattern",
            ImmutableList.of(
                ExpressionTemplate.create(
                    ImmutableMap.of(
                        "s", UClassType.create("java.lang.String"),
                        "p", UClassType.create("java.util.regex.Pattern")),
                    UBinary.create(
                        Kind.EQUAL_TO,
                        UMatches.create(CountingMatcher.class, true, UFreeIdent.create("s")),
                        UFreeIdent.create("p")),
                    UPrimitiveType.BOOLEAN)),
            ImmutableList.of());

    JCCompilationUnit cu =
        compileSingleUnit(
            forSourceLines(
                "IncompleteClosureTarget",
                """
                public class IncompleteClosureTarget {
                  boolean f(String s, Object extra) {
                    return s == extra;
                  }
                }
                """));

    // Inject a ClassType whose ClassSymbol throws during types.closure(...) to simulate a
    // CompletionFailure on an incomplete classpath.
    ClassSymbol brokenSym =
        new ClassSymbol(
            0,
            Names.instance(context).fromString("Broken"),
            Symtab.instance(context).unnamedModule.unnamedPackage);
    brokenSym.completer =
        sym -> {
          throw new RuntimeException("simulated incomplete classpath");
        };
    Type brokenType =
        new Type.ClassType(Type.noType, com.sun.tools.javac.util.List.nil(), brokenSym);
    new TreeScanner() {
      @Override
      public void visitVarDef(JCVariableDecl tree) {
        if (tree.name.contentEquals("extra")) {
          tree.type = brokenType;
        }
        super.visitVarDef(tree);
      }
    }.scan(cu);

    RefasterRuleIndex<Integer> index =
        RefasterRuleIndex.create(ImmutableList.of(new RuleEntry<>(0, rule)));
    List<Description> descriptions = new ArrayList<>();
    index.apply(new TreePath(cu), context, (k, d) -> descriptions.add(d));

    // Class pre-filtering must fail open when closure computation throws, so the rule runs and
    // invokes CountingMatcher on `s` rather than being pruned.
    assertThat(descriptions).isEmpty();
    assertThat(CountingMatcher.invocations.get()).isEqualTo(1);
  }

  @Test
  public void selfSuppression_skipsOwnTemplateClassInFullCuAndSubtree() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "SelfSuppressedRule",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class SelfSuppressedRule {
                  @BeforeTemplate boolean before(String s) { return s.equals(""); }
                  @AfterTemplate boolean after(String s) { return s.isEmpty(); }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "SelfSuppressedRule",
            """
            public class SelfSuppressedRule {
              boolean insideTemplate(String s) { return s.equals(""); }
              static class ExternalCaller {
                boolean call(String s) { return s.equals(""); }
              }
            }
            class SiblingCaller {
              boolean call(String s) { return s.equals(""); }
            }
            """);

    // Inside SelfSuppressedRule (including nested ExternalCaller) is self-suppressed;
    // SiblingCaller matches once.
    assertThat(assertIndexedMatchesBaseline(rules, target)).hasSize(1);

    JCCompilationUnit cu = compileSingleUnit(target);
    List<TreePath> methodPaths = new ArrayList<>();
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitMethod(MethodTree node, Void unused) {
        methodPaths.add(getCurrentPath());
        return super.visitMethod(node, null);
      }
    }.scan(cu, null);
    assertThat(assertIndexedMatchesBaseline(rules, cu, methodPaths)).hasSize(1);
  }

  private static final String TESTDATA_TEMPLATE_DIR =
      "com/google/errorprone/refaster/testdata/template";
  private static final String TESTDATA_INPUT_DIR = "com/google/errorprone/refaster/testdata/input";

  private static final ImmutableList<String> TESTDATA_CORPUS_TEMPLATES =
      ImmutableList.of(
          "AnonymousClassTemplate",
          "AnyOfTemplate",
          "ArrayTemplate",
          "AsVarargsTemplate",
          "AssertTemplate",
          "AutoboxingTemplate",
          "BinaryTemplate",
          "BlockPlaceholderTemplate",
          "ComparisonChainTemplate",
          "DiamondTemplate",
          "EmitCommentBeforeTemplate",
          "EmitCommentTemplate",
          "ExplicitTypesPreservedTemplate",
          "GenericPlaceholderTemplate",
          "IfFallthroughTemplate",
          "IfTemplate",
          "ImplicitTypesInlinedTemplate",
          "ImportClassDirectlyConflictTemplate",
          "ImportClassDirectlyTemplate",
          "InferLambdaBodyType",
          "InferLambdaType",
          "InferredThisTemplate",
          "IsInstanceTemplate",
          "LabelTemplate",
          "LambdaImplicitType",
          "LiteralTemplate",
          "MayOptionallyUseTemplate",
          "MemberSelectAndMethodParameterDisambiguationTemplate",
          "MethodInvocationTemplate",
          "MultiBoundTemplate",
          "MultipleReferencesToIdentifierTemplate",
          "NestedClassTemplate",
          "NonJdkTypeTemplate",
          "OneLineToTwoTemplate",
          "ParenthesesOptionalTemplate",
          "PlaceholderAllowedVarsTemplate",
          "PlaceholderAllowsIdentityTemplate",
          "PlaceholderTemplate",
          "PrecedenceSensitiveTemplate",
          "ReturnPlaceholderTemplate",
          "SamePackageImportsTemplate",
          "ShadowedImportClassDirectlyTemplate",
          "ShadowedImportTemplate",
          "ShadowedJavaLangImportTemplate",
          "ShadowedNestedImportTemplate",
          "StaticFieldTemplate",
          "StaticImportClassTokenTemplate",
          "SuppressWarningsTemplate",
          "TopLevelTemplate",
          "TryMultiCatchTemplate",
          "TryTemplate",
          "TwoLinesToOneTemplate",
          "TypeArgumentsMethodInvocationTemplate",
          "UnnecessaryLambdaParens",
          "UnqualifiedMethodTemplate",
          "VarargTemplate",
          "VariableDeclTemplate",
          "VoidExpressionPlaceholderTemplate",
          "WildcardTemplate",
          "WildcardUnificationTemplate");

  private static final ImmutableSet<String> ZERO_MATCH_CORPUS_TEMPLATES =
      ImmutableSet.of("MemberSelectAndMethodParameterDisambiguationTemplate");

  @Test
  public void testdataCorpus_matchesBaselineOnAllTemplates() {
    record CorpusSlice(String templateName, int startIdx, int endIdx) {}

    List<RefasterRule<?, ?>> allRules = new ArrayList<>();
    List<CorpusSlice> slices = new ArrayList<>();
    for (String templateName : TESTDATA_CORPUS_TEMPLATES) {
      int start = allRules.size();
      ImmutableList<RefasterRule<?, ?>> rules =
          extractRules(
              forResource(String.format("%s/%s.java", TESTDATA_TEMPLATE_DIR, templateName)));
      assertWithMessage("Expected at least one rule in %s", templateName).that(rules).isNotEmpty();
      allRules.addAll(rules);
      slices.add(new CorpusSlice(templateName, start, allRules.size()));
    }

    List<RuleEntry<Integer>> allEntries = new ArrayList<>(allRules.size());
    for (int i = 0; i < allRules.size(); i++) {
      allEntries.add(new RuleEntry<>(i, allRules.get(i)));
    }
    RefasterRuleIndex<Integer> sharedIndex = RefasterRuleIndex.create(allEntries);

    for (CorpusSlice slice : slices) {
      JavaFileObject input =
          forResource(String.format("%s/%sExample.java", TESTDATA_INPUT_DIR, slice.templateName()));
      JCCompilationUnit cu = compileSingleUnit(input);
      ImmutableList<TreePath> paths = ImmutableList.of(new TreePath(cu));

      List<RecordedMatch> baseline = new ArrayList<>();
      for (int i = 0; i < allRules.size(); i++) {
        int ruleIdx = i;
        allRules
            .get(i)
            .apply(paths.getFirst(), context, d -> baseline.add(toRecordedMatch(ruleIdx, d, cu)));
      }

      List<RecordedMatch> indexed = new ArrayList<>();
      sharedIndex.applyAll(
          cu, paths, context, k -> true, (k, d) -> indexed.add(toRecordedMatch(k, d, cu)), null);
      indexed.sort(Comparator.comparingInt(RecordedMatch::ruleIndex));

      assertWithMessage("Shared-index parity failed on %sExample.java", slice.templateName())
          .that(indexed)
          .containsExactlyElementsIn(baseline)
          .inOrder();

      List<RecordedMatch> ownMatches = new ArrayList<>();
      for (RecordedMatch match : baseline) {
        if (match.ruleIndex() >= slice.startIdx() && match.ruleIndex() < slice.endIdx()) {
          ownMatches.add(match);
        }
      }
      if (ZERO_MATCH_CORPUS_TEMPLATES.contains(slice.templateName())) {
        assertWithMessage("Expected zero matches for negative corpus test %s", slice.templateName())
            .that(ownMatches)
            .isEmpty();
      } else {
        assertWithMessage("Expected at least one match for corpus test %s", slice.templateName())
            .that(ownMatches)
            .isNotEmpty();
      }
    }
  }

  @Test
  public void dispatchAndStatementKindHooks_matchLambdaMemberRefCastThrowDoWhileAndSynchronized() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "UncoveredHooksTemplates",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                import java.util.function.Function;
                public class UncoveredHooksTemplates {
                  static class LambdaRule {
                    @BeforeTemplate
                    Function<String, Integer> before() {
                      return s -> s.length();
                    }
                    @AfterTemplate
                    Function<String, Integer> after() {
                      return String::length;
                    }
                  }
                  static class MemberRefRule {
                    @BeforeTemplate
                    Function<String, String> before() {
                      return String::trim;
                    }
                    @AfterTemplate
                    Function<String, String> after() {
                      return String::strip;
                    }
                  }
                  static class TypeCastRule {
                    @BeforeTemplate
                    String before(Object o) {
                      return (String) o;
                    }
                    @AfterTemplate
                    String after(Object o) {
                      return String.valueOf(o);
                    }
                  }
                  static class ThrowRule {
                    @BeforeTemplate
                    void before(String msg) {
                      throw new IllegalArgumentException(msg);
                    }
                    @AfterTemplate
                    void after(String msg) {
                      throw new IllegalStateException(msg);
                    }
                  }
                  static class DoWhileRule {
                    @BeforeTemplate
                    void before(boolean c) {
                      do {
                        System.out.println();
                      } while (c);
                    }
                    @AfterTemplate
                    void after(boolean c) {
                      while (c) {
                        System.out.println();
                      }
                    }
                  }
                  static class SynchronizedRule {
                    @BeforeTemplate
                    void before(Object lock) {
                      synchronized (lock) {
                        System.out.println();
                      }
                    }
                    @AfterTemplate
                    void after(Object lock) {
                      System.out.println();
                    }
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "UncoveredHooksTarget",
            """
            import java.util.function.Function;
            public class UncoveredHooksTarget {
              Function<String, Integer> lambda() {
                return x -> x.length();
              }
              Function<String, String> memberRef() {
                return String::trim;
              }
              String cast(Object o) {
                return (String) o;
              }
              void throwStmt(String msg) {
                throw new IllegalArgumentException(msg);
              }
              void doWhileStmt(boolean c) {
                do {
                  System.out.println();
                } while (c);
              }
              void syncStmt(Object lock) {
                synchronized (lock) {
                  System.out.println();
                }
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(Iterables.transform(matches, RecordedMatch::ruleIndex))
        .containsExactly(0, 1, 2, 3, 4, 5);
  }

  @Test
  public void unknownUTreeAndUStatementSubclasses_failSafeToWildcardAndNoRequirements() {
    UExpression customExpr =
        new UExpression() {
          @Override
          public Choice<Unifier> visitLiteral(LiteralTree literal, Unifier unifier) {
            return Choice.condition(Objects.equals(literal.getValue(), "sentinel"), unifier);
          }

          @Override
          public JCExpression inline(Inliner inliner) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Kind getKind() {
            return Kind.OTHER;
          }

          @Override
          public <R, D> R accept(TreeVisitor<R, D> visitor, D data) {
            // Even if visited with a TreeScanner, a custom node's accept() must not cause
            // requirements to be inferred when collectRequirements is not overridden.
            return UClassIdent.create("com.example.NeverPresent").accept(visitor, data);
          }
        };

    USimpleStatement customStmt =
        new USimpleStatement() {
          @Override
          public Choice<Unifier> visitEmptyStatement(EmptyStatementTree node, Unifier unifier) {
            return Choice.of(unifier);
          }

          @Override
          public JCStatement inline(Inliner inliner) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Kind getKind() {
            return Kind.OTHER;
          }

          @Override
          public <R, D> R accept(TreeVisitor<R, D> visitor, D data) {
            return UClassIdent.create("com.example.NeverPresent").accept(visitor, data);
          }
        };

    ExpressionTemplate exprTemplate =
        ExpressionTemplate.create(
            ImmutableMap.of(), customExpr, UClassType.create("java.lang.String"));
    BlockTemplate blockTemplate = BlockTemplate.create(customStmt);

    RefasterRule<?, ?> exprRule =
        RefasterRule.create("CustomExprRule", ImmutableList.of(exprTemplate), ImmutableList.of());
    RefasterRule<?, ?> blockRule =
        RefasterRule.create("CustomBlockRule", ImmutableList.of(blockTemplate), ImmutableList.of());

    JavaFileObject target =
        forSourceLines(
            "CustomUTreeTarget",
            """
            public class CustomUTreeTarget {
              String f() {
                ;
                return "sentinel";
              }
            }
            """);

    ImmutableList<RecordedMatch> matches =
        assertIndexedMatchesBaseline(ImmutableList.of(exprRule, blockRule), target);
    assertThat(Iterables.transform(matches, RecordedMatch::checkName))
        .containsExactly("CustomExprRule", "CustomBlockRule");
  }

  @Test
  public void varVariableDecl_intersectsTypeTreeAndVariableTypeRequirements() {
    BlockTemplate typeOnlyVarDecl =
        BlockTemplate.create(
            UVariableDecl.create("x", UClassIdent.create("com.example.OnlyInTypeTree")));
    assertThat(RefasterRuleIndex.extractRequirements(typeOnlyVarDecl).requiredClassIdents())
        .isEmpty();

    // When getType() and getVariableType() disagree, their intersection is empty so neither an
    // explicitly-typed target nor a `var` target can be falsely pruned.
    BlockTemplate mismatchedVarDecl =
        BlockTemplate.create(
            UVariableDecl.create(
                "x",
                UClassIdent.create("java.lang.String"),
                UClassType.create("java.math.BigInteger"),
                /* initializer= */ null));
    assertThat(RefasterRuleIndex.extractRequirements(mismatchedVarDecl).requiredClassIdents())
        .isEmpty();
    RefasterRule<?, ?> mismatchedRule =
        RefasterRule.create(
            "MismatchedVarDecl", ImmutableList.of(mismatchedVarDecl), ImmutableList.of());
    JavaFileObject explicitOnlyTarget =
        forSourceLines(
            "ExplicitOnlyTarget",
            """
            public class ExplicitOnlyTarget {
              void f() {
                String s;
              }
            }
            """);
    assertThat(assertIndexedMatchesBaseline(ImmutableList.of(mismatchedRule), explicitOnlyTarget))
        .hasSize(1);

    // When both agree, the shared class requirement is retained.
    BlockTemplate matchingVarDecl =
        BlockTemplate.create(
            UVariableDecl.create(
                "x",
                UClassIdent.create("com.example.Shared"),
                UClassType.create("com.example.Shared"),
                /* initializer= */ null));
    assertThat(RefasterRuleIndex.extractRequirements(matchingVarDecl).requiredClassIdents())
        .containsExactly("com.example.Shared");

    // When getType() is null (`var` in template), getVariableType() is required unconditionally.
    BlockTemplate nullTypeVarDecl =
        BlockTemplate.create(
            UVariableDecl.create(
                "x",
                /* type= */ null,
                UClassType.create("com.example.VarOnly"),
                /* initializer= */ null));
    assertThat(RefasterRuleIndex.extractRequirements(nullTypeVarDecl).requiredClassIdents())
        .containsExactly("com.example.VarOnly");
  }

  @Test
  public void create_rejectsUnknownTemplateSubclass() {
    Template<TemplateMatch> customTemplate =
        new Template<>() {
          @Override
          public ImmutableClassToInstanceMap<Annotation> annotations() {
            return ImmutableClassToInstanceMap.of();
          }

          @Override
          public ImmutableList<UTypeVar> ruleTypeVariables() {
            return ImmutableList.of();
          }

          @Override
          public ImmutableList<UTypeVar> templateTypeVariables() {
            return ImmutableList.of();
          }

          @Override
          public Template<TemplateMatch> withRuleTypeVariables(
              Iterable<UTypeVar> ruleTypeVariables) {
            return this;
          }

          @Override
          public ImmutableMap<String, UType> expressionArgumentTypes() {
            return ImmutableMap.of();
          }

          @Override
          public ImmutableList<TemplateMatch> match(
              JCTree tree, Context context, JCCompilationUnit compilationUnit) {
            return ImmutableList.of();
          }

          @Override
          public Fix replace(TemplateMatch match) {
            throw new UnsupportedOperationException();
          }
        };
    RefasterRule<?, ?> customRule =
        RefasterRule.create(
            "CustomTemplateRule", ImmutableList.of(customTemplate), ImmutableList.of());
    ImmutableList<RuleEntry<Integer>> entries = ImmutableList.of(new RuleEntry<>(0, customRule));

    IllegalArgumentException thrown =
        assertThrows(IllegalArgumentException.class, () -> RefasterRuleIndex.create(entries));
    assertThat(thrown).hasMessageThat().contains("Unsupported Template subclass");
  }

  @Test
  public void symbolExprDispatch_includesAnnotationKinds() {
    assertThat(UClassIdent.create("java.lang.Override").classifyRootDispatch().kinds())
        .containsAtLeast(Kind.ANNOTATION, Kind.TYPE_ANNOTATION);
    assertThat(
            UStaticIdent.create("java.lang.Override", "X", UPrimitiveType.INT)
                .classifyRootDispatch()
                .kinds())
        .containsAtLeast(Kind.ANNOTATION, Kind.TYPE_ANNOTATION);
    assertThat(
            UMethodIdent.create(
                    UClassIdent.create("java.lang.Override"),
                    "m",
                    UMethodType.create(UPrimitiveType.VOID))
                .classifyRootDispatch()
                .kinds())
        .containsAtLeast(Kind.ANNOTATION, Kind.TYPE_ANNOTATION);
  }

  @Test
  public void varVariableDeclTarget_matchesExplicitTypeTemplate() {
    ImmutableList<RefasterRule<?, ?>> rules =
        extractRules(
            forSourceLines(
                "VarDeclTemplate",
                """
                import com.google.errorprone.refaster.annotation.AfterTemplate;
                import com.google.errorprone.refaster.annotation.BeforeTemplate;
                public class VarDeclTemplate {
                  @BeforeTemplate
                  String before(String input) {
                    String trimmed = input.trim();
                    return trimmed;
                  }

                  @AfterTemplate
                  String after(String input) {
                    return input.trim();
                  }
                }
                """));

    JavaFileObject target =
        forSourceLines(
            "VarDeclTarget",
            """
            public class VarDeclTarget {
              String clean(String input) {
                var s = input.trim();
                return s;
              }
            }
            """);

    ImmutableList<RecordedMatch> matches = assertIndexedMatchesBaseline(rules, target);
    assertThat(matches).hasSize(1);
  }

  @Test
  public void sharedClassResolution_resolvesValidAndRejectsMissingClassesConsistently()
      throws Exception {
    JavaFileObject target =
        forSourceLines(
            "ResolveClassTarget",
            """
            public class ResolveClassTarget {}
            """);
    JCCompilationUnit cu = compileSingleUnit(target);
    MatchContext matchContext = new MatchContext(context, cu);
    Unifier uncachedUnifier = new Unifier(context, cu);
    Unifier cachedUnifier = new Unifier(matchContext, null, null, true);
    Inliner inliner = uncachedUnifier.createInliner();

    ClassSymbol stringSym = inliner.resolveClass("java.lang.String");
    assertThat(uncachedUnifier.resolveClassOrNull("java.lang.String")).isSameInstanceAs(stringSym);
    assertThat(cachedUnifier.resolveClassOrNull("java.lang.String")).isSameInstanceAs(stringSym);

    String missing = "com.example.DoesNotExistForRefasterTest";
    assertThat(uncachedUnifier.resolveClassOrNull(missing)).isNull();
    assertThat(cachedUnifier.resolveClassOrNull(missing)).isNull();
    assertThrows(CouldNotResolveImportException.class, () -> inliner.resolveClass(missing));
  }
}
