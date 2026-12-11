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

import static com.google.common.truth.TruthJUnit.assume;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.JUnit4;

/// Tests for [CheckedExceptionNotThrown].
@RunWith(JUnit4.class)
public final class CheckedExceptionNotThrownTest {
  private final BugCheckerRefactoringTestHelper helper =
      BugCheckerRefactoringTestHelper.newInstance(CheckedExceptionNotThrown.class, getClass());

  private final CompilationTestHelper compilationHelper =
      CompilationTestHelper.newInstance(CheckedExceptionNotThrown.class, getClass());

  @Test
  public void noExceptionThrown_entireThrowsBlockRemoved() {
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              /**
               * Frobnicate
               *
               * @throws Exception foo
               */
              void test() throws Exception {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public final class Test {
              /** Frobnicate */
              void test() {}
            }
            """)
        .doTest();
  }

  @Test
  public void exceptionActuallyThrown_noChange() {
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              void test() throws Exception {
                Thread.sleep(1);
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void overridable_noChange() {
    helper
        .addInputLines(
            "Test.java",
            """
            public class Test {
              void test() throws Exception {}
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void thrownViaGenericChecked() {
    helper
        .addInputLines(
            "Test.java",
            """
            import java.util.Optional;

            public final class Test {
              int test(Optional<Integer> x) throws Exception {
                return x.orElseThrow(() -> new Exception());
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void thrownViaGenericUnchecked() {
    helper
        .addInputLines(
            "Test.java",
            """
            import java.util.Optional;

            public final class Test {
              int test(Optional<Integer> x) throws Exception {
                return x.orElseThrow(() -> new IllegalStateException());
              }
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            import java.util.Optional;

            public final class Test {
              int test(Optional<Integer> x) {
                return x.orElseThrow(() -> new IllegalStateException());
              }
            }
            """)
        .doTest();
  }

  @Test
  public void oneCheckedOneUnchecked() {
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              void test() throws IllegalStateException, Exception {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public final class Test {
              void test() throws IllegalStateException {}
            }
            """)
        .doTest();
  }

  @Test
  public void oneCheckedOneUnchecked_finding() {
    compilationHelper
        .addSourceLines(
            "Test.java",
            """
            public final class Test {
              // BUG: Diagnostic contains: (Exception)
              void test() throws IllegalStateException, Exception {}
            }
            """)
        .doTest();
  }

  @Test
  public void ignoredOnTestMethods() {
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              @org.junit.Test
              void test() throws IllegalStateException, Exception {}
            }
            """)
        .expectUnchanged()
        .setTestOnly()
        .doTest();
  }

  @Test
  public void exceptionActuallyThrownInFieldInitializer() {
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              Test() throws Exception {}

              int f = test();

              static int test() throws Exception {
                Thread.sleep(1);
                return 1;
              }
            }
            """)
        .expectUnchanged()
        .doTest();
  }

  @Test
  public void markdown_trailingLinks() {
    assume().that(Runtime.version().feature()).isAtLeast(23);
    helper
        .addInputLines(
            "Test.java",
            """
            public final class Test {
              /// Frobnicate.
              ///
              /// @throws Exception if [String]
              void shortcutLink() throws Exception {}

              /// Frobnicate.
              ///
              /// @throws Exception if [the string][String]
              void labeledLink() throws Exception {}

              /// Frobnicate.
              ///
              /// @throws Exception if [String][]
              void collapsedLink() throws Exception {}

              /// Frobnicate.
              ///
              /// @throws Exception if [Test#helper(
              ///   int, int)]
              void wrappedLink() throws Exception {}

              /// Frobnicate.
              ///
              /// @throws Exception if [String]
              /// @throws IllegalStateException if [Integer]
              /// @throws IllegalArgumentException if [Long]
              void oneCheckedTwoUnchecked()
                  throws IllegalStateException, IllegalArgumentException, Exception {}

              void helper(int a, int b) {}
            }
            """)
        .addOutputLines(
            "Test.java",
            """
            public final class Test {
              /// Frobnicate.
              void shortcutLink() {}

              /// Frobnicate.
              void labeledLink() {}

              /// Frobnicate.
              void collapsedLink() {}

              /// Frobnicate.
              void wrappedLink() {}

              /// Frobnicate.
              ///
              /// @throws IllegalStateException if [Integer]
              /// @throws IllegalArgumentException if [Long]
              void oneCheckedTwoUnchecked()
                  throws IllegalStateException, IllegalArgumentException {}

              void helper(int a, int b) {}
            }
            """)
        .doTest();
  }
}
