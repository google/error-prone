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

/// Unit tests for [InvalidLink] bug pattern.
@RunWith(JUnit4.class)
public final class InvalidLinkTest {
  private final CompilationTestHelper helper =
      CompilationTestHelper.newInstance(InvalidLink.class, getClass());

  private final BugCheckerRefactoringTestHelper refactoring =
      BugCheckerRefactoringTestHelper.newInstance(InvalidLink.class, getClass());

  @Test
  public void httpLink() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** {@link https://foo/bar/baz} */
              void foo();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** <a href="https://foo/bar/baz">link</a> */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void httpLink_lineBreak() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /** {@link https://foo/bar/baz foo} */
              void foo();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /** <a href="https://foo/bar/baz">foo</a> */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void badMethodLink() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: The reference `#bar()` to a method doesn't resolve
              /** {@link #bar()} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void badMethodLink_erasureHint() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test<T> {
              // BUG: Diagnostic contains: erasure
              /** {@link #bar(Test<String>)} */
              void foo(Test<String> foo);
            }
            """)
        .doTest();
  }

  @Test
  public void validLinks() {
    helper
        .addSourceLines(
            "Test.java",
"""
import java.util.List;

interface Test {
  /** {@link Test} {@link List} {@link IllegalArgumentException} {@link #foo} {@link #foo()} */
  void foo();
}
""")
        .doTest();
  }

  @Test
  public void dontComplainAboutFullyQualified() {
    helper
        .addSourceLines(
            "Test.java",
            """
            /** {@link i.dont.exist.B#foo} */
            interface A {}
            """)
        .doTest();
  }

  @Test
  public void qualifiedMethodLink_classExistsMemberDoesnt() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            interface Test {
              // BUG: Diagnostic contains: The reference `List#nonExistent()` to a method doesn't resolve
              /** {@link List#nonExistent()} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void qualifiedMethodLink_classExistsMemberDoesnt_fullyQualified() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              // BUG: Diagnostic contains: The reference `java.util.List#nonExistent()` to a method doesn't
              // resolve
              /** {@link java.util.List#nonExistent()} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void qualifiedMethodLink_classDoesntExist() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /** {@link com.google.NonExistent#method()} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void qualifiedMethodLink_generics() {
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            interface Test {
              // BUG: Diagnostic contains: erasure
              /** {@link List#add(List<String>)} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void shouldBeMethodLink() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            /** {@link frobnicate} */
            interface A {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /** {@link #frobnicate} */
            interface A {}
            """)
        .doTest();
  }

  @Test
  public void shouldBeParameterReference() {
    refactoring
        .addInputLines(
            "Test.java",
            """
            class Test {
              /** Pass in a {@link bar} */
              void foo(String bar) {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Test {
              /** Pass in a {@code bar} */
              void foo(String bar) {}
            }
            """)
        .doTest();
  }

  @Test
  public void multiField() {
    helper
        .addSourceLines(
            "Param.java",
            """
            @interface Param {
              String name() default "";
            }
            """)
        .addSourceLines(
            "Test.java",
            """
            @interface Test {
              /** Pass in a {@link Tuple<Object>} */
              Param extraPositionals() default @Param(name = "");
            }
            """)
        .doTest();
  }

  @Test
  public void emptyLinkTest() {
    helper
        .addSourceLines(
            "Test.java",
            """
            interface Test {
              /** {@link} */
              void foo();
            }
            """)
        .doTest();
  }

  @Test
  public void markdown() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            public class Test {
              // BUG: Diagnostic contains: `bar` is a parameter
              /// Hello [bar]
              static void foo(int bar) {}
            }
            """)
        .setArgs("--release", "22")
        .doTest();
  }

  @Test
  public void markdown_parameterFix() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            public class Test {
              /// Hello [bar], [the param][bar], [bar][], [bar][bar], and {@link bar}.
              static void foo(int bar) {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              /// Hello `bar`, `bar`, `bar`, `bar`, and `bar`.
              static void foo(int bar) {}
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_lowercaseProse_noFalsePositive() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            public class Test {
              /// Returns the value [optional] or [default] or [defaultValue].
              ///
              /// Sets matrix[i][j] to [value] for index [n], in [read/write] or [a/b] mode.
              /// Also [frobnicate(
              ///   int, int)] and [String#valueOf(char\\[\\])].
              static void foo() {}
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_outerClassMemberLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            class Outer {
              void frobnicate() {}

              class Inner {
                /// Calls [frobnicate] and [the method][frobnicate].
                void foo() {}
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            class Outer {
              void frobnicate() {}

              class Inner {
                /// Calls [#frobnicate] and [the method][#frobnicate].
                void foo() {}
              }
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_explicitInlineLink_shouldBeMethodLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            /// {@link frobnicate}
            interface A {}
            """)
        .addOutputLines(
            "Test.java",
            """
            /// {@link #frobnicate}
            interface A {}
            """)
        .doTest();
  }

  @Test
  public void markdown_badMethodLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addSourceLines(
            "Test.java",
            """
            import java.util.List;

            interface Test {
              // BUG: Diagnostic contains: The reference `#nonExistent()` to a method doesn't resolve
              /// [#nonExistent()]
              void foo();

              // BUG: Diagnostic contains: The reference `List#nonExistent()` to a method doesn't resolve
              /// [List#nonExistent()]
              void bar();

              // BUG: Diagnostic contains: to a method doesn't resolve
              /// [#baz(
              ///   int, int)]
              void baz();
            }
            """)
        .doTest();
  }

  @Test
  public void markdown_httpLink() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    refactoring
        .addInputLines(
            "Test.java",
            """
            interface Test {
              /// {@link https://foo/bar/baz}
              void foo();

              /// {@link https://foo/bar/baz foo}
              void bar();
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            interface Test {
              /// [link](https://foo/bar/baz)
              void foo();

              /// [foo](https://foo/bar/baz)
              void bar();
            }
            """)
        .doTest();
  }

  // https://bugs.openjdk.org/browse/JDK-8371248
  @Test
  public void crash() {
    assume().that(Runtime.version().feature()).isLessThan(26);
    helper
        .addSourceLines(
            "Test.java",
            """
            public class Test {
              // BUG: Diagnostic contains:
              /** {@link double.NAN} */
              static void foo() {}
            }
            """)
        .doTest();
  }

  // https://bugs.openjdk.org/browse/JDK-8371248
  @Test
  public void markdown_crash() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    assume().that(Runtime.version().feature()).isLessThan(26);
    refactoring
        .addInputLines(
            "Test.java",
            """
            public class Test {
              /// [double.NAN]
              static void foo() {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public class Test {
              /// `double.NAN`
              static void foo() {}
            }
            """)
        .doTest();
  }
}
