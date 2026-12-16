/*
 * Copyright 2021 The Error Prone Authors.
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

import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [AlreadyChecked].
@RunWith(JUnit4.class)
public final class AlreadyCheckedTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(AlreadyChecked.class, getClass());

  @Test
  public void elseChecksSameVariable() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {
                  // BUG: Diagnostic contains: false
                } else if (a) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void thisAndThat() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a, boolean b) {
                if (a && b) {
                } else if (a) {
                } else if (b) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void guardBlock() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {
                  return;
                }
                // BUG: Diagnostic contains: false
                if (a) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void guardBlock_returnFromElse() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (!a) {
                } else {
                  return;
                }
                // BUG: Diagnostic contains: false
                if (a) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void withinLambda() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.stream.Stream;

            class Test {
              public Stream<String> test(Stream<String> xs, String x) {
                if (x.isEmpty()) {
                  return Stream.empty();
                }
                return xs.filter(
                    // BUG: Diagnostic contains: x.isEmpty()
                    y -> x.isEmpty() || y.equals(x));
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checkedInDifferentMethods() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            class Test {
              private final ImmutableList<Integer> foos = null;

              public boolean a() {
                if (foos.isEmpty()) {
                  return true;
                }
                return false;
              }

              public boolean b() {
                return foos.isEmpty();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checkedInLambdaAndAfter() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import com.google.common.collect.ImmutableList;

            class Test {
              private final ImmutableList<Integer> foos = null;

              public boolean a() {
                ImmutableList.of().stream().anyMatch(x -> true);
                if (foos.isEmpty()) {
                  return true;
                }
                // BUG: Diagnostic contains:
                return foos.isEmpty();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedTwice() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {
                  // BUG: Diagnostic contains: true
                  if (a) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedThrice() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {
                  // BUG: Diagnostic contains: true
                  if (a) {}
                  // BUG: Diagnostic contains: true
                  if (a) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedTwice_negated() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {
                  // BUG: Diagnostic contains: true
                  if (!a) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedTwice_atTopLevel() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                if (a) {}
                if (a) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedTwice_asPartOfAnd() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a, boolean b, boolean c) {
                if (a && b) {
                  // BUG: Diagnostic contains: true
                  if (a && c) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void sameVariableCheckedTwice_butOuterIfNotSimple() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a, boolean b, boolean c) {
                if ((a && b) || b) {
                  if (a && c) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void complexExpression() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a, boolean b, boolean c) {
                if (!a || (b && c)) {
                } else if (b) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void notFinal_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a) {
                a = true;
                if (a) {
                } else if (a) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void ternaryWithinIf() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int test(boolean a) {
                if (a) {
                  // BUG: Diagnostic contains: true
                  return a ? 1 : 2;
                }
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void equalsCheckedTwice() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int test(String a) {
                if (a.equals("a")) {
                  // BUG: Diagnostic contains: true
                  return a.equals("a") ? 1 : 2;
                }
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void equalsCheckedTwice_comparedToDifferentConstant() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int test(String a) {
                if (a.equals("b")) {
                  return a.equals("a") ? 1 : 2;
                }
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void comparedUsingBinaryEquals() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int test(int a, int b) {
                if (a == 1) {
                  if (a == b) {
                    return 3;
                  }
                  // BUG: Diagnostic contains:
                  return a != 1 ? 1 : 2;
                }
                return 0;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void checkedTwiceWithinTernary() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public int test(int a) {
                // BUG: Diagnostic contains:
                return a == 1 ? (a == 1 ? 1 : 2) : 2;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void durationsComparedUsingFactoryMethods() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.time.Duration;

            class Test {
              public void test(Duration a, Duration b) {
                if (a.equals(Duration.ofSeconds(1))) {
                  if (a.equals(Duration.ofSeconds(2))) {}
                  // BUG: Diagnostic contains:
                  if (a.equals(Duration.ofSeconds(1))) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void durationsComparedUsingFactoryMethods_withDifferentImport() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import static java.time.Duration.ofSeconds;

            import java.time.Duration;

            class Test {
              public void test(Duration a, Duration b) {
                if (a.equals(Duration.ofSeconds(1))) {
                  if (a.equals(Duration.ofSeconds(2))) {}
                  // BUG: Diagnostic contains:
                  if (a.equals(ofSeconds(1))) {}
                  // BUG: Diagnostic contains:
                  if (a.equals(java.time.Duration.ofSeconds(1))) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void autoValues() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import com.google.auto.value.AutoValue;

            class Test {
              public void test(Foo a, Foo b) {
                if (a.bar().equals("foo") && a.bar().equals(b.bar())) {
                  // BUG: Diagnostic contains:
                  if (a.bar().equals("foo")) {}
                  // BUG: Diagnostic contains:
                  if (a.bar().equals(b.bar())) {}
                }
              }

              @AutoValue
              abstract static class Foo {
                abstract String bar();
              }
            }
            """)
        .doTest();
  }

  @Test
  public void autoValue_withEnum() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import com.google.auto.value.AutoValue;
            import com.google.errorprone.annotations.Immutable;

            class Test {
              public void test(Foo a, Foo b) {
                if (a.bar().equals(E.A)) {
                  // BUG: Diagnostic contains:
                  if (a.bar().equals(E.A)) {}
                }
              }

              @AutoValue
              abstract static class Foo {
                abstract E bar();
              }

              @Immutable
              private enum E {
                A
              }
            }
            """)
        .doTest();
  }

  @Test
  public void fieldCheckedTwice() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private final String a = "foo";

              public void test(String a) {
                if (this.a.equals(a)) {
                  // BUG: Diagnostic contains:
                  if (this.a.equals(a)) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void knownQuantityPassedToMethod() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void test(boolean a) {
                if (a) {
                  set(a);
                }
              }

              void set(boolean a) {}
            }
            """)
        .doTest();
  }

  @Test
  public void equalsCalledTwiceOnMutableType_noFinding() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            class Test {
              private final List<String> xs = null;

              public boolean e(List<String> ys) {
                if (xs.equals(ys)) {
                  return true;
                }
                return xs.equals(ys);
              }
            }
            """)
        .doTest();
  }

  @Test
  public void i3914() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void test(boolean a, boolean b) {
                if (a && b) return;
                if (a) {
                } else if (b) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void b312047923() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              void test() {
                boolean a = true;
                loop:
                while (true) {
                  if (false && a) {
                    a = false;
                  } else {
                  }
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void i5710() {
    helper
        .addSourceLines(
            "Demo.java",
            """
            package com.example;

            public enum Demo {
              ;

              final String val;

              Demo(String v) {
                val = v;
              }

              static Demo min = null;

              static Demo minLength() {
                if (min == null) {
                  for (Demo d : Demo.values()) {
                    if (min == null) {
                      min = d;
                    } else if (d.val.length() < min.val.length()) {
                      min = d;
                    }
                  }
                }
                return min;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void staticFieldAccessedViaClass() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private static final boolean A = Boolean.getBoolean("a");

              public void test() {
                if (A) {
                  // BUG: Diagnostic contains: true
                  if (Test.A) {}
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void repeatedEarlyReturns_doNotLeakAcrossMethods() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              private final boolean a = true;

              public void f() {
                if (a) {
                  return;
                }
                // BUG: Diagnostic contains: false
                if (a) {
                  return;
                }
              }

              public void g() {
                if (a) {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void disjunctionInElse() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              public void test(boolean a, boolean b) {
                if (a || b) {
                  // BUG: Diagnostic contains: false
                } else if (b) {
                }
              }
            }
            """)
        .doTest();
  }

  @Test
  public void i6506() {
    helper
        .addSourceLines(
            "Test.java",
            """
            class Test {
              String test(String someArg, Result result) {
                if (someArg.isEmpty()) {
                  return "some-reply";
                }
                return switch (result) {
                  case Result.Nah(final var reason) -> reason;
                };
              }

              sealed interface Result {
                record Nah(String reason) implements Result {}
              }
            }
            """)
        .doTest();
  }
}
