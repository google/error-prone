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

package com.google.errorprone.bugpatterns.javadoc;

import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Unit tests for [InvalidParam] bug pattern.
@RunWith(JUnit4.class)
public final class InvalidParamTest {
  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidParam.class, getClass());

  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(InvalidParam.class, getClass());

  @Test
  public void badParameterName_positioning() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param <T> baz // BUG: Diagnostic contains: Parameter name `c` is unknown
               * @param c foo
               * @param b bar
               */
              <T> void foo(int a, int b);
            }
            """)
        .doTest();
  }

  @Test
  public void badColon() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param c: foo
               */
              <T> void foo(int c);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param c foo
               */
              <T> void foo(int c);
            }
            """)
        .doTest();
  }

  @Test
  public void badParameterName() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param <T> baz
               * @param c foo
               * @param b bar
               */
              <T> void foo(int a, int b);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param <T> baz
               * @param a foo
               * @param b bar
               */
              <T> void foo(int a, int b);
            }
            """)
        .doTest();
  }

  @Test
  public void badTypeParameterName() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param <S> baz
               * @param a bar
               */
              <T> void foo(int a);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /**
               * @param <T> baz
               * @param a bar
               */
              <T> void foo(int a);
            }
            """)
        .doTest();
  }

  @Test
  public void verySimilarCodeParam() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** {@code foabar}, {@code barfoo} */
              void foo(int foobar);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** {@code foobar}, {@code barfoo} */
              void foo(int foobar);
            }
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void verySimilarCodeParam_diagnosticMessage() {
    helper
        .addSourceLines(
            "Test.java",
"""
interface Test {
  /**
   * // BUG: Diagnostic contains: `foabar` is very close to the parameter `foobar`
   * {@code foabar},
   * {@code barfoo}
   */
  void foo(int foobar);
}
""")
        .doTest();
  }

  @Test
  public void negative() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /**
               * Frobnicates a {@code foobarbaz}.
               *
               * @param <T> baz
               * @param a bar
               * @param b quux
               */
              <T> void foo(int a, int b, int foobarbaz);
            }
            """)
        .doTest();
  }

  @Test
  public void excludedName_noMatchDespiteSimilarParam() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /** Returns {@code true}. */
              boolean foo(int tree);
            }
            """)
        .doTest();
  }

  @Test
  public void negative_record() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @param name Name.
             */
            public record Test(String name) {}
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void badParameterName_record() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * // BUG: Diagnostic contains: Parameter name `bar` is unknown
             * @param bar Foo.
             */
            public record Test(String foo) {}
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void multipleConstructors_record() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @param foo Foo.
             * @param bar Bar.
             */
            public record Test(String foo, Integer bar) {
              public Test(Integer bar) {
                this(null, bar);
              }

              /**
               * // BUG: Diagnostic contains: Parameter name `bar` is unknown
               * @param bar Foo.
               */
              public Test(String foo) {
                this(foo, null);
              }
            }
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void typeParameter_record() {
    helper
        .addSourceLines(
            "Negative.java",
            """
            /**
             * @param <T> The type parameter.
             * @param contents Contents.
             * @param bar Bar.
             */
            public record Negative<T>(T contents, String bar) {}
            """)
        .addSourceLines(
            "Positive.java",
            """
            /**
             * // BUG: Diagnostic contains: Parameter name `E` is unknown
             * @param <E> The type parameter.
             * @param contents Contents.
             * @param bar Bar.
             */
            public record Positive<T>(T contents, String bar) {}
            """)
        .doTest();
  }

  @Test
  public void compactConstructor_record() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @param name Name.
             */
            public record Test(String name) {
              public Test {}
            }
            """)
        .doTest();
  }

  @Test
  @SuppressWarnings("MisformattedTestData")
  public void normalConstructor_record() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /**
             * @param name Name.
             */
            public record Test(String name) {
              /**
               * // BUG: Diagnostic contains: Parameter name `foo` is unknown
               * @param foo Name.
               */
              public Test(String name) {
                this.name = name;
              }
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_badColon() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// @param c: foo
              <T> void foo(int c);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// @param c foo
              <T> void foo(int c);
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_verySimilarCodeParam() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// Uses — `foabar`, ``foabar``, ` foabar `, [the `foabar`][Test], and `barfoo`.
              ///
              /// @param foobar also mentions `foabar`
              void foo(int foobar);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// Uses — `foobar`, ``foobar``, ` foobar `, [the `foobar`][Test], and `barfoo`.
              ///
              /// @param foobar also mentions `foobar`
              void foo(int foobar);
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_verySimilarCodeParam_record() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// Holds `foabar`.
            public record Test(int foobar) {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// Holds `foobar`.
            public record Test(int foobar) {}
            """)
        .doTest();
  }

  // Intentional line break inside a multi-line code span.
  @SuppressWarnings("MisformattedTestData")
  @Test
  public void markdown_verySimilarCodeParam_ignoresBlocksAndExclusions() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /// Returns `true`, literal \\`foabar\\`, and wrapped `
              /// foabar `.
              ///
              /// ```java
              /// `foabar`
              /// ```
              ///
              ///     `foabar`
              boolean foo(int tree, int foobar);
            }
            """)
        .doTest();
  }

  // BUG marker comment inside Javadoc intentionally prevents line reflowing.
  @SuppressWarnings("MisformattedTestData")
  @Test
  public void markdown_verySimilarCodeParam_diagnosticMessage() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /// // BUG: Diagnostic contains: is very close to the parameter
              /// `foabar`,
              /// `barfoo`
              void foo(int foobar);
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_trailingLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// Summary.
              ///
              /// @param unknown see [String]
              /// @param a valid
              void shortcutLink(int a);

              /// Summary.
              ///
              /// @param unknown see [the string][String]
              /// @param a valid
              void labeledLink(int a);

              /// Summary.
              ///
              /// @param a valid
              /// @param unknown see [Test#helper(
              ///   int, int)]
              void wrappedLink(int a);

              void helper(int a, int b);
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// Summary.
              ///
              /// @param a valid
              void shortcutLink(int a);

              /// Summary.
              ///
              /// @param a valid
              void labeledLink(int a);

              /// Summary.
              ///
              /// @param a valid
              void wrappedLink(int a);

              void helper(int a, int b);
            }
            """)
        .doTest();
  }
}
