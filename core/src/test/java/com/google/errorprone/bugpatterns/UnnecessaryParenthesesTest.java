/*
 * Copyright 2018 The Error Prone Authors.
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

import static com.google.common.truth.TruthJUnit.assume;

import com.google.auto.value.processor.AutoValueProcessor;
import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// [UnnecessaryParentheses]Test
@RunWith(JUnit4.class)
public class UnnecessaryParenthesesTest {
  private final BugCheckerRefactoringTestHelper testHelper =
      BugCheckerRefactoringTestHelper.newInstance(UnnecessaryParentheses.class, getClass());
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(UnnecessaryParentheses.class, getClass());

  @Test
  public void test() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            class Test {
              void f(int x) {
                if (true) System.err.println((x));
              }
            }
            """)
        .addOutputLines(
            "out/Test.java",
            """
            class Test {
              void f(int x) {
                if (true) System.err.println(x);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void anonymousClass() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            import com.google.common.base.Function;
            import com.google.common.collect.Iterables;
            import java.util.List;

            class Test {
              Iterable<Integer> f(List<Integer> l) {
                return Iterables.transform(
                    l,
                    (new Function<Integer, Integer>() {
                      public Integer apply(Integer a) {
                        return a * 2;
                      }
                    }));
              }
            }
            """)
        .addOutputLines(
            "out/Test.java",
            """
            import com.google.common.base.Function;
            import com.google.common.collect.Iterables;
            import java.util.List;

            class Test {
              Iterable<Integer> f(List<Integer> l) {
                return Iterables.transform(
                    l,
                    new Function<Integer, Integer>() {
                      public Integer apply(Integer a) {
                        return a * 2;
                      }
                    });
              }
            }
            """)
        .doTest();
  }

  @Test
  public void binaryTrees() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              int e() {
                // BUG: Diagnostic contains:
                return ("b").hashCode();
              }

              int f() {
                return ("a" + "b").hashCode();
              }

              int g() {
                return (1 + 2) & 3;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void methodReference() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Predicate;

            class Test {
              Predicate<Test> foo(Predicate<Test> a) {
                // BUG: Diagnostic contains:
                return foo((this::equals));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambdaLambda() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Function;

            class Test {
              Function<Void, Function<Void, Void>> r = x -> (y -> y);
            }
            """)
        .doTest();
  }

  @Test
  public void lambda() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.function.Function;

            class Test {
              Function<Void, Void> f() {
                // BUG: Diagnostic contains:
                Function<Void, Void> r = (y -> y);
                // BUG: Diagnostic contains:
                return (y -> y);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void lambdaExpressionTrees() {
    assume().that(Runtime.version().feature()).isAtLeast(22);
    testHelper
        .addInputLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              void withParens(List<String> list) {
                list.forEach((_) -> System.out.println());
                list.forEach((unused) -> System.out.println());
                list.forEach((String unused) -> System.out.println());
              }

              void withoutParens(List<String> list) {
                list.forEach(_ -> System.out.println());
                list.forEach(unused -> System.out.println());
              }
            }
            """)
        // TODO(kak): we probably should remove unnecessary parentheses from LambdaExpressionTrees.
        // Note that the parentheses are not a ParenthesizedTree node: In the AST, when you have
        // (_) -> ..., the (_) is not represented as a ParenthesizedTree node wrapping an
        // expression. Instead, the parentheses are just syntactical tokens that are part of the
        // LambdaExpressionTree node itself.
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void unaryPostFixParenthesesNotNeeded() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              void print(Integer i) {
                int j = (i++) + 2;
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              void print(Integer i) {
                int j = i++ + 2;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void unaryPostFixParenthesesNeeded() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void print(Integer i) {
                (i++).toString();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void unaryPreFixParenthesesNeeded() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void print(Integer i) {
                (++i).toString();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void negativeStatements() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void print(boolean b, int i) {
                if (b) {}
                while (b) {}
                do {} while (b);
                switch (i) {
                }
                synchronized (this) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void positiveStatements() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              int f(boolean b, Integer x) {
                assert (b);
                return (x);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              int f(boolean b, Integer x) {
                assert b;
                return x;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void switchExpression() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public boolean match(String value) {
                return switch (value) {
                  case "true" -> true;
                  case "false" -> false;
                  default -> throw new RuntimeException("Unable to match");
                };
              }
            }
            """)
        .expectNoDiagnostics()
        .doTest();
  }

  @Test
  public void unaryMinus() {
    testHelper
        .addInputLines(
            "Test.java",
            """
            class Test {
              public void f() {
                Double d = (Double) (-1.0);
                d = (double) (-1.0);
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              public void f() {
                Double d = (Double) (-1.0);
                d = (double) -1.0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void annotationsWithoutTrailingParentheses() {
    helper
        .addSourceLines(
            "Test.java",
            """
            @Deprecated(forRemoval = true)
            class Test {
              @Override
              public String toString() {
                return "Test";
              }
            }
            """)
        .expectNoDiagnostics()
        .doTest();
  }

  @Test
  public void annotationWithTrailingParentheses() {
    testHelper
        .addInputLines(
            "in/Test.java",
            """
            @Deprecated(forRemoval = true)
            class Test {
              @Override()
              public String toString() {
                return "Test";
              }
            }
            """)
        .addOutputLines(
            "out/Test.java",
            """
            @Deprecated(forRemoval = true)
            class Test {
              @Override
              public String toString() {
                return "Test";
              }
            }
            """)
        // Using TEXT_MATCH because the ASTs are the same with or without the parentheses!
        .doTest();
  }

  @Test
  public void recordParameters() {
    testHelper
        .addInputLines(
            "R.java",
            """
            import com.google.auto.value.AutoBuilder;
            import org.checkerframework.checker.nullness.qual.Nullable;
            import org.checkerframework.dataflow.qual.Pure;

            /**
             * A record with parameters.
             *
             * @param x parameter x
             * @param y parameter y
             * @param z parameter z
             */
            public record R(@Pure boolean x, @Pure @Nullable String y, @Pure @Nullable String z) {
              @AutoBuilder
              public abstract static class Builder {}
            }
            """)
        .expectUnchanged()
        .setArgs("-processor", AutoValueProcessor.class.getName())
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData") // intentionally testing @Anno()
  public void recordComponentAnnotation() {
    testHelper
        .addInputLines(
            "Anno.java",
            """
            @interface Anno {
              int value() default 0;
            }
            """)
        .expectUnchanged()
        .addInputLines(
            "Test.java",
            """
            class Test {
              record Implicit(@Anno() int x, @Anno((1)) int y) {}

              record Compact(@Anno() int x, @Anno((1)) int y) {
                Compact {
                  int z = (x);
                }
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              record Implicit(@Anno int x, @Anno(1) int y) {}

              record Compact(@Anno int x, @Anno(1) int y) {
                Compact {
                  int z = x;
                }
              }
            }
            """)
        .doTest();
  }
}
